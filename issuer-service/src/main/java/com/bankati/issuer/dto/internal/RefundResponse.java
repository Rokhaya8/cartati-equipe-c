package com.bankati.issuer.dto.internal;

import java.time.LocalDate;
import java.util.UUID;

import com.bankati.issuer.domain.Authorization;
import com.bankati.issuer.domain.Money;
import com.bankati.issuer.domain.Refund;
import com.bankati.issuer.domain.TransactionStatus;

/** refundedTotal : total remboursé sur ce paiement, celui-ci compris. */
public record RefundResponse(UUID refundId, UUID transactionId, TransactionStatus transactionStatus,
                             long refundedTotal, LocalDate clearingDate) {

    public static RefundResponse of(Refund refund, Authorization a) {
        return new RefundResponse(refund.getId(), a.getTransactionId(), a.getStatus(),
                Money.toCents(a.getRefundedTotal()), refund.getClearingDate());
    }
}
