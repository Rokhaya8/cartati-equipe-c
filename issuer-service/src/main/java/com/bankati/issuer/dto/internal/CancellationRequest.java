package com.bankati.issuer.dto.internal;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.CancellationReason;

import jakarta.validation.constraints.NotNull;

public record CancellationRequest(
        @NotNull UUID transactionId,
        @NotNull CancellationReason reason,
        @NotNull Instant requestedAt
) {
}
