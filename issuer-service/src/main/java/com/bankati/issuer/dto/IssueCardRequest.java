package com.bankati.issuer.dto;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Plafonds facultatifs, en centimes. Les valeurs par défaut viennent de la configuration. */
public record IssueCardRequest(
        @NotNull UUID accountId,
        @Min(100) @Max(100_000_000) Long dailyLimit,
        @Min(100) @Max(100_000_000) Long monthlyLimit
) {
}
