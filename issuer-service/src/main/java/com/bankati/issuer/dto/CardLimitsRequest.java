package com.bankati.issuer.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Montants en centimes. */
public record CardLimitsRequest(
        @NotNull @Min(100) @Max(100_000_000) Long dailyLimit,
        @NotNull @Min(100) @Max(100_000_000) Long monthlyLimit
) {
}
