package com.bankati.issuer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.Authorization;
import com.bankati.issuer.domain.Channel;
import com.bankati.issuer.domain.Money;
import com.bankati.issuer.domain.RefusalCode;
import com.bankati.issuer.domain.TransactionStatus;

public record OperationResponse(UUID transactionId, String merchantName, long amount, Channel channel,
                                TransactionStatus status, RefusalCode refusalCode, String maskedPan,
                                long refundedTotal, Instant decidedAt) {

    public static OperationResponse of(Authorization a) {
        return new OperationResponse(a.getTransactionId(), a.getMerchantName(), Money.toCents(a.getAmount()),
                a.getChannel(), a.getStatus(), a.getRefusalCode(), a.getMaskedPan(),
                Money.toCents(a.getRefundedTotal()), a.getDecidedAt());
    }
}
