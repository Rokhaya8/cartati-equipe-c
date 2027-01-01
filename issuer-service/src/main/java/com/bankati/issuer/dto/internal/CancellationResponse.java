package com.bankati.issuer.dto.internal;

import java.util.UUID;

import com.bankati.issuer.domain.Authorization;
import com.bankati.issuer.domain.RefusalCode;
import com.bankati.issuer.domain.TransactionStatus;

/**
 * status : ANNULEE, ou REFUSEE si le paiement avait déjà été refusé (rien à libérer).
 * transactionKnown : faux si l'annulation est arrivée avant la demande.
 */
public record CancellationResponse(UUID transactionId, TransactionStatus status, RefusalCode refusalCode,
                                   boolean transactionKnown) {

    public static CancellationResponse of(Authorization a) {
        return new CancellationResponse(a.getTransactionId(), a.getStatus(), a.getRefusalCode(),
                !a.isCancelledBeforeRequest());
    }
}
