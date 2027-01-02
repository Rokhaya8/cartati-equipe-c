package com.bankati.issuer.service;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import io.micrometer.core.instrument.Metrics;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.crypto.CardCrypto;
import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.Authorization;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.Money;
import com.bankati.issuer.domain.PaymentAuthentication;
import com.bankati.issuer.domain.RefusalCode;
import com.bankati.issuer.domain.TransactionStatus;
import com.bankati.issuer.dto.internal.AuthenticatedPayment;
import com.bankati.issuer.dto.internal.AuthorizationRequest;
import com.bankati.issuer.dto.internal.AuthorizationResponse;
import com.bankati.issuer.dto.internal.CardPayment;
import com.bankati.issuer.dto.internal.ResolvedWalletPayment;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.AuthorizationRepository;
import com.bankati.issuer.repository.CardRepository;
import com.bankati.issuer.repository.PaymentAuthenticationRepository;

/**
 * Décide si un paiement est accepté. Tout se passe dans UNE transaction de base de données :
 * soit la réservation ET la réponse sont enregistrées, soit aucune des deux.
 */
@Component
public class AuthorizationProcessor {

    private static final Logger log = LoggerFactory.getLogger(AuthorizationProcessor.class);
    static final String AUTHORIZATIONS_METRIC = "cartati.authorizations";
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private final AuthorizationRepository authorizations;
    private final PaymentAuthenticationRepository authentications;
    private final CardRepository cards;
    private final AccountRepository accounts;
    private final CardVerifier cardVerifier;
    private final CardCrypto crypto;
    private final OtpProperties otp;
    private final SecureRandom random = new SecureRandom();

    public AuthorizationProcessor(AuthorizationRepository authorizations,
                                  PaymentAuthenticationRepository authentications, CardRepository cards,
                                  AccountRepository accounts, CardVerifier cardVerifier, CardCrypto crypto,
                                  OtpProperties otp) {
        this.authorizations = authorizations;
        this.authentications = authentications;
        this.cards = cards;
        this.accounts = accounts;
        this.cardVerifier = cardVerifier;
        this.crypto = crypto;
        this.otp = otp;
    }

    @Transactional
    public AuthorizationResponse decide(AuthorizationRequest request) {
        // Heure de référence, prise avant d'attendre un verrou : une carte virtuelle qui expire juste après reste acceptée.
        Instant receivedAt = Instant.now();
        String hash = hash(request);
        Authorization existing = authorizations.findByTransactionId(request.transactionId()).orElse(null);
        if (existing != null) {
            return replay(existing, hash);
        }

        BigDecimal amount = Money.fromCents(request.amount());
        CardVerifier.Result checked = switch (request.payment()) {
            case CardPayment card -> cardVerifier.verify(card, receivedAt);
            case ResolvedWalletPayment wallet -> cardVerifier.verify(wallet, receivedAt);
            case AuthenticatedPayment authenticated -> checkOtp(authenticated, request, amount, receivedAt);
        };

        Card card = checked.card();
        Authorization authorization = new Authorization(request.transactionId(), hash, amount, request.currency(),
                request.channel(), request.merchant().merchantId(), request.merchant().name(),
                request.merchant().country(), card);

        RefusalCode refusal = checked.refusal() != null ? checked.refusal() : reserve(card, amount, request.merchant().merchantId());
        if (refusal == null) {
            authorization.accept(newAuthorizationCode());
        } else {
            authorization.refuse(refusal);
        }
        authorizations.save(authorization);
        log.info("Décision {} code={} carte={} montant={}", authorization.getStatus(), refusal,
                authorization.getMaskedPan(), amount);
        countDecision(authorization.getStatus(), refusal);
        return AuthorizationResponse.of(authorization);
    }

    /**
     * Compte les décisions pour Grafana (métrique cartati_authorizations_total), seulement une fois la transaction
     * validée : une décision annulée par la base n'est pas comptée, et une réponse rejouée non plus.
     */
    private static void countDecision(TransactionStatus status, RefusalCode refusal) {
        Runnable count = () -> Metrics.counter(AUTHORIZATIONS_METRIC,
                "status", status.name(),
                "refusal", refusal == null ? "AUCUN" : refusal.name()).increment();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    count.run();
                }
            });
        } else {
            count.run();
        }
    }

    /** Appelé quand deux demandes identiques sont arrivées en même temps et que l'autre a gagné. */
    @Transactional(readOnly = true)
    public AuthorizationResponse replay(AuthorizationRequest request) {
        return replay(authorizations.findByTransactionId(request.transactionId()).orElseThrow(), hash(request));
    }

    private CardVerifier.Result checkOtp(AuthenticatedPayment payment, AuthorizationRequest request, BigDecimal amount,
                                         Instant receivedAt) {
        PaymentAuthentication authentication =
                authentications.findByIdForUpdate(payment.authenticationId()).orElse(null);
        if (authentication == null || authentication.getCardId() == null) {
            return new CardVerifier.Result(null, RefusalCode.OTP_INVALIDE);
        }
        Card card = cards.findById(authentication.getCardId()).orElseThrow();
        if (!authentication.allows(request.transactionId(), amount, request.merchant().merchantId(), otp.useWithin())) {
            return new CardVerifier.Result(card, RefusalCode.OTP_INVALIDE);
        }
        authentication.markUsed();
        // La carte a pu être bloquée pendant que le client saisissait son code.
        return new CardVerifier.Result(card, card.refusalReason(receivedAt).orElse(null));
    }

    /**
     * Le verrou est pris AVANT de lire les plafonds et le solde. Deux paiements simultanés
     * passent donc l'un après l'autre, et le second voit la réservation du premier.
     */
    private RefusalCode reserve(Card card, BigDecimal amount, UUID merchantId) {
        Account account = accounts.findByIdForUpdate(card.getAccountId()).orElseThrow();
        if (account.isClosed()) {
            // La carte prépayée a été clôturée pendant que ce paiement attendait le verrou.
            return RefusalCode.CARTE_BLOQUEE;
        }
        RefusalCode refusal = card.isVirtual() ? checkVirtual(card, amount, merchantId) : checkLimits(card, amount);
        if (refusal != null) {
            return refusal;
        }
        if (!account.canReserve(amount)) {
            return RefusalCode.SOLDE_INSUFFISANT;
        }
        account.reserve(amount);
        return null;
    }

    /** Un paiement annulé ne compte pas : après une panne, le client peut réutiliser sa carte à usage unique. */
    private RefusalCode checkVirtual(Card card, BigDecimal amount, UUID merchantId) {
        List<UUID> paidMerchants = authorizations.findPaidMerchants(card.getId());
        if (card.isSingleUse() && !paidMerchants.isEmpty()) {
            return RefusalCode.CARTE_EXPIREE;
        }
        // Le premier commerçant payé devient le seul autorisé.
        if (card.isSingleMerchant() && !paidMerchants.isEmpty() && !paidMerchants.contains(merchantId)) {
            return RefusalCode.CARTE_BLOQUEE;
        }
        return exceeds(card, amount, card.getCreatedAt(), card.getMaxAmount()) ? RefusalCode.PLAFOND_DEPASSE : null;
    }

    private RefusalCode checkLimits(Card card, BigDecimal amount) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        boolean tooMuch = exceeds(card, amount, startOf(today), card.getDailyLimit())
                || exceeds(card, amount, startOf(today.withDayOfMonth(1)), card.getMonthlyLimit());
        return tooMuch ? RefusalCode.PLAFOND_DEPASSE : null;
    }

    private static Instant startOf(LocalDate day) {
        return day.atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    private boolean exceeds(Card card, BigDecimal amount, Instant since, BigDecimal limit) {
        return authorizations.totalAcceptedSince(card.getId(), since).add(amount).compareTo(limit) > 0;
    }

    private AuthorizationResponse replay(Authorization existing, String hash) {
        if (existing.isCancelledBeforeRequest()) {
            log.info("Demande arrivée après son annulation : rien n'est réservé");
            return AuthorizationResponse.of(existing);
        }
        if (!existing.getRequestHash().equals(hash)) {
            throw BusinessException.conflict("IDEMPOTENCY_CONFLICT", "Transaction déjà reçue avec un contenu différent");
        }
        log.info("Demande d'autorisation déjà traitée, même réponse renvoyée");
        return AuthorizationResponse.of(existing);
    }

    private String hash(AuthorizationRequest r) {
        String payment = switch (r.payment()) {
            case CardPayment card -> card.pan() + "|" + card.expiry();
            case ResolvedWalletPayment wallet -> "portefeuille|" + wallet.pan() + "|" + wallet.expiry();
            case AuthenticatedPayment authenticated -> authenticated.authenticationId().toString();
        };
        return crypto.requestHash("%d|%s|%s|%s|%s|%s|%s".formatted(r.amount(), r.currency(), r.channel(),
                r.merchant().merchantId(), r.merchant().name(), r.merchant().country(), payment));
    }

    private String newAuthorizationCode() {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 6; i++) {
            code.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        }
        return code.toString();
    }
}
