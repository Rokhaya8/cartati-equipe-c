package com.bankati.issuer.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** @param identityVerified l'agent a contrôlé la pièce d'identité : le solde maximum est plus élevé */
public record PrepaidCardRequest(@NotNull UUID ownerId, @NotNull Boolean identityVerified) {
}
