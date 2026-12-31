package com.bankati.issuer.dto;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * @param maxAmount      total de tous les paiements, en centimes
 * @param validityHours  durée de vie, de 1 à 24 heures
 * @param singleUse      la carte s'arrête après un paiement accepté
 * @param singleMerchant le premier commerçant payé devient le seul autorisé
 */
public record VirtualCardRequest(
        @NotNull UUID accountId,
        @NotNull @Min(100) @Max(100_000_000) Long maxAmount,
        @NotNull @Min(1) @Max(24) Integer validityHours,
        @NotNull Boolean singleUse,
        @NotNull Boolean singleMerchant
) {
}
