package com.bankati.issuer.dto.internal;

import java.time.LocalDate;
import java.util.UUID;

import com.bankati.issuer.domain.Authorization;
import com.bankati.issuer.domain.TransactionStatus;

public record CaptureResponse(UUID transactionId, TransactionStatus status, LocalDate clearingDate) {

    public static CaptureResponse of(Authorization a) {
        return new CaptureResponse(a.getTransactionId(), a.getStatus(), a.getClearingDate());
    }
}
