package com.bankati.issuer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.Money;
import com.bankati.issuer.domain.Transfer;
import com.bankati.issuer.domain.TransferType;

/** Recharge ou clôture d'une carte prépayée. cash : espèces déposées au guichet. */
public record TransferResponse(UUID id, TransferType type, UUID cardId, long amount, boolean cash, Instant createdAt) {

    public static TransferResponse of(Transfer transfer) {
        return new TransferResponse(transfer.getId(), transfer.getType(), transfer.getCardId(),
                Money.toCents(transfer.getAmount()), transfer.getFromAccountId() == null, transfer.getCreatedAt());
    }
}
