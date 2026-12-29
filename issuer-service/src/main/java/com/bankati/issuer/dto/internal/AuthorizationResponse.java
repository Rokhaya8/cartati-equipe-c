package com.bankati.issuer.dto.internal;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.Authorization;
import com.bankati.issuer.domain.RefusalCode;
import com.bankati.issuer.domain.TransactionStatus;

public record AuthorizationResponse(
        UUID transactionId,
        TransactionStatus status,
        RefusalCode refusalCode,
        String authorizationCode,
        String maskedPan,
        Instant decidedAt
) {
    public static AuthorizationResponse of(Authorization authorization) {
        // Rejouée après une capture, la demande d'autorisation reçoit sa réponse d'origine.
        TransactionStatus status = switch (authorization.getStatus()) {
            case CAPTUREE, REMBOURSEE -> TransactionStatus.AUTORISEE;
            default -> authorization.getStatus();
        };
        return new AuthorizationResponse(authorization.getTransactionId(), status, authorization.getRefusalCode(),
                authorization.getAuthorizationCode(), authorization.getMaskedPan(), authorization.getDecidedAt());
    }
}
