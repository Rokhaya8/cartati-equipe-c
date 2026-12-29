package com.bankati.issuer.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.crypto.CardCrypto;
import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.Money;
import com.bankati.issuer.domain.PaymentAuthentication;
import com.bankati.issuer.dto.OtpView;
import com.bankati.issuer.dto.internal.AuthenticationRequest;
import com.bankati.issuer.dto.internal.AuthenticationResponse;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.PaymentAuthenticationRepository;

/**
 * Partie « base de données » de l'étape OTP. Séparée de AuthenticationService pour que
 * @Transactional fonctionne : Spring l'ignore quand une méthode en appelle une autre de sa propre classe.
 */
@Component
public class AuthenticationProcessor {

    private static final Logger log = LoggerFactory.getLogger(AuthenticationProcessor.class);

    private final PaymentAuthenticationRepository authentications;
    private final AccountRepository accounts;
    private final CardVerifier cardVerifier;
    private final CardCrypto crypto;
    private final OtpProperties otp;

    public AuthenticationProcessor(PaymentAuthenticationRepository authentications, AccountRepository accounts,
                                   CardVerifier cardVerifier, CardCrypto crypto, OtpProperties otp) {
        this.authentications = authentications;
        this.accounts = accounts;
        this.cardVerifier = cardVerifier;
        this.crypto = crypto;
        this.otp = otp;
    }

    @Transactional
    public Started start(AuthenticationRequest request) {
        String hash = hash(request);
        PaymentAuthentication existing = authentications.findByTransactionId(request.transactionId()).orElse(null);
        if (existing != null) {
            return replay(existing, hash);
        }

        BigDecimal amount = Money.fromCents(request.amount());
        CardVerifier.Result card = cardVerifier.verify(request.card(), Instant.now());
        if (card.refusal() != null) {
            log.info("Authentification refusée code={}", card.refusal());
            return new Started(AuthenticationResponse.of(authentications.save(PaymentAuthentication.refused(
                    request.transactionId(), hash, amount, request.merchant().merchantId(), request.merchant().name(),
                    card.refusal()))), null, null);
        }

        UUID id = UUID.randomUUID();
        String code = crypto.newOtp();
        PaymentAuthentication authentication = authentications.save(PaymentAuthentication.otpSent(
                id, request.transactionId(), hash, amount, request.merchant().merchantId(), request.merchant().name(),
                card.card(), crypto.otpHash(id, code), otp.validity()));
        Account account = accounts.findById(card.card().getAccountId()).orElseThrow();
        log.info("Code OTP créé authentification={} carte={}", id, authentication.getMaskedPan());

        String sms = "Code %s pour payer %s DH chez %s. Ne le donnez à personne."
                .formatted(code, amount.toPlainString().replace('.', ','), request.merchant().name());
        return new Started(AuthenticationResponse.of(authentication), account.getOwnerId(), sms);
    }

    /** Appelé quand deux demandes identiques sont arrivées en même temps et que l'autre a gagné. */
    @Transactional(readOnly = true)
    public Started replay(AuthenticationRequest request) {
        return replay(authentications.findByTransactionId(request.transactionId()).orElseThrow(), hash(request));
    }

    @Transactional(readOnly = true)
    public OtpView view(UUID authenticationId) {
        return OtpView.of(authentications.findById(authenticationId).orElseThrow(AuthenticationProcessor::unknown),
                otp.maxAttempts());
    }

    /**
     * Un code faux est une réponse normale, pas une exception : une exception annulerait
     * la transaction, et le nombre d'essais ne serait jamais enregistré.
     */
    @Transactional
    public OtpView submitCode(UUID authenticationId, String code) {
        PaymentAuthentication authentication =
                authentications.findByIdForUpdate(authenticationId).orElseThrow(AuthenticationProcessor::unknown);
        if (authentication.isWaitingForCode()) {
            if (CardCrypto.same(authentication.getOtpHash(), crypto.otpHash(authenticationId, code))) {
                authentication.acceptCode();
            } else {
                authentication.rejectCode(otp.maxAttempts());
            }
            log.info("Code OTP reçu authentification={} résultat={} essais ratés={}",
                    authenticationId, authentication.getStatus(), authentication.getAttempts());
        }
        return OtpView.of(authentication, otp.maxAttempts());
    }

    private Started replay(PaymentAuthentication existing, String hash) {
        if (!existing.getRequestHash().equals(hash)) {
            throw BusinessException.conflict("IDEMPOTENCY_CONFLICT", "Transaction déjà reçue avec un contenu différent");
        }
        log.info("Demande d'authentification déjà traitée, même réponse renvoyée");
        return new Started(AuthenticationResponse.of(existing), null, null);
    }

    /** Le CVV n'entre pas dans l'empreinte : rien ne doit être stocké à partir de lui. */
    private String hash(AuthenticationRequest r) {
        return crypto.requestHash("%d|%s|%s|%s|%s|%s|%s".formatted(r.amount(), r.currency(), r.merchant().merchantId(),
                r.merchant().name(), r.merchant().country(), r.card().pan(), r.card().expiry()));
    }

    private static BusinessException unknown() {
        return BusinessException.notFound("Authentification inconnue");
    }

    /** sms est null quand aucun message n'est à envoyer (refus ou doublon). */
    public record Started(AuthenticationResponse response, UUID ownerId, String sms) {
        @Override
        public String toString() {
            return "Started[" + response + "]";
        }
    }
}
