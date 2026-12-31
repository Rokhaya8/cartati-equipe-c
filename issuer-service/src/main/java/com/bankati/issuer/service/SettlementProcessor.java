package com.bankati.issuer.service;

import java.math.BigDecimal;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.Authorization;
import com.bankati.issuer.domain.Money;
import com.bankati.issuer.domain.Refund;
import com.bankati.issuer.domain.TransactionStatus;
import com.bankati.issuer.dto.internal.CaptureRequest;
import com.bankati.issuer.dto.internal.CaptureResponse;
import com.bankati.issuer.dto.internal.RefundRequest;
import com.bankati.issuer.dto.internal.RefundResponse;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.AuthorizationRepository;
import com.bankati.issuer.repository.RefundRepository;

/**
 * Débit (capture) et remboursement. Chaque méthode est UNE transaction : le solde et la trace
 * de l'opération changent ensemble, ou pas du tout.
 *
 * Ordre des verrous, partout le même : d'abord le paiement, ensuite le compte prépayé, enfin le compte courant.
 */
@Component
public class SettlementProcessor {

    private static final Logger log = LoggerFactory.getLogger(SettlementProcessor.class);

    private final AuthorizationRepository authorizations;
    private final AccountRepository accounts;
    private final RefundRepository refunds;

    public SettlementProcessor(AuthorizationRepository authorizations, AccountRepository accounts,
                               RefundRepository refunds) {
        this.authorizations = authorizations;
        this.accounts = accounts;
        this.refunds = refunds;
    }

    /** L'état de la carte n'est pas revérifié : la banque s'est engagée au moment de l'autorisation. */
    @Transactional
    public CaptureResponse capture(CaptureRequest request) {
        Authorization authorization = locked(request.transactionId());
        BigDecimal amount = Money.fromCents(request.amount());
        if (authorization.getStatus() != TransactionStatus.AUTORISEE && !authorization.isCaptured()) {
            throw invalidTransition("Seul un paiement autorisé peut être débité");
        }
        if (authorization.getAmount().compareTo(amount) != 0) {
            throw BusinessException.unprocessable("AMOUNT_MISMATCH", "Montant différent du montant autorisé");
        }
        if (authorization.isCaptured()) {
            log.info("Débit déjà fait, même réponse renvoyée");
            return CaptureResponse.of(authorization);
        }
        accounts.findByIdForUpdate(authorization.getAccountId()).orElseThrow().debitReserved(amount);
        authorization.capture(request.clearingDate());
        log.info("Paiement débité, montant={} journée={}", amount, request.clearingDate());
        return CaptureResponse.of(authorization);
    }

    /** Accepté même si la carte est bloquée ou expirée : l'argent retourne sur le compte, pas sur la carte. */
    @Transactional
    public Refunded refund(RefundRequest request) {
        Authorization authorization = locked(request.transactionId());
        BigDecimal amount = Money.fromCents(request.amount());
        Refund existing = refunds.findById(request.refundId()).orElse(null);
        if (existing != null) {
            if (!existing.isSame(request.transactionId(), amount)) {
                throw BusinessException.conflict("IDEMPOTENCY_CONFLICT",
                        "Remboursement déjà reçu avec un contenu différent");
            }
            log.info("Remboursement déjà fait, même réponse renvoyée");
            return new Refunded(RefundResponse.of(existing, authorization), null, null);
        }
        if (!authorization.isCaptured()) {
            throw invalidTransition("Seul un paiement débité peut être remboursé");
        }
        if (amount.compareTo(authorization.refundable()) > 0) {
            throw BusinessException.unprocessable("REFUND_LIMIT_EXCEEDED",
                    "Le total remboursé dépasserait le montant payé");
        }
        Account account = creditedAccount(authorization.getAccountId());
        account.credit(amount);
        authorization.refund(amount);
        Refund refund = refunds.save(new Refund(request.refundId(), request.transactionId(), amount, account.getId(),
                request.clearingDate()));
        log.info("Remboursement crédité, montant={} total={} journée={}", amount, authorization.getRefundedTotal(),
                request.clearingDate());
        return new Refunded(RefundResponse.of(refund, authorization), account.getOwnerId(),
                authorization.getMerchantName());
    }

    /** Carte prépayée clôturée : l'argent va sur le compte bancaire choisi par le client à la clôture. */
    private Account creditedAccount(UUID accountId) {
        Account account = accounts.findByIdForUpdate(accountId).orElseThrow();
        return account.isClosed() ? accounts.findByIdForUpdate(account.getClosedToAccountId()).orElseThrow() : account;
    }

    private Authorization locked(UUID transactionId) {
        return authorizations.findByTransactionIdForUpdate(transactionId).orElseThrow(() ->
                new BusinessException(HttpStatus.NOT_FOUND, "UNKNOWN_TRANSACTION", "Transaction inconnue de la banque"));
    }

    private static BusinessException invalidTransition(String message) {
        return BusinessException.conflict("INVALID_TRANSITION", message);
    }

    /** clientToNotify est null si le remboursement avait déjà été fait : pas de deuxième SMS. */
    public record Refunded(RefundResponse response, UUID clientToNotify, String merchantName) {
    }
}
