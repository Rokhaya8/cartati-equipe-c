package com.bankati.issuer.dto;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Recharge depuis un compte bancaire du client.
 *
 * @param topUpId choisi par l'écran. Renvoyer le même ne recharge pas deux fois.
 */
public record TopUpRequest(
        @NotNull UUID topUpId,
        @NotNull UUID accountId,
        @NotNull @Min(100) @Max(100_000_000) Long amount
) {
}
