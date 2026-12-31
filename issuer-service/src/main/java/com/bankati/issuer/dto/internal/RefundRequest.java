package com.bankati.issuer.dto.internal;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record RefundRequest(
        @NotNull UUID refundId,
        @NotNull UUID transactionId,
        @NotNull @Min(1) @Max(100_000_000) Long amount,
        @NotNull @Pattern(regexp = "MAD") String currency,
        @NotNull LocalDate clearingDate,
        @NotNull Instant requestedAt
) {
}
