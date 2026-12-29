package com.bankati.issuer.dto;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** @param initialDeposit premier dépôt, en centimes */
public record OpenAccountRequest(
        @NotNull UUID ownerId,
        @NotNull @Min(0) @Max(100_000_000) Long initialDeposit
) {
}
