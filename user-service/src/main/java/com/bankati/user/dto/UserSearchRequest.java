package com.bankati.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/** Envoyé dans le corps, pas dans l'adresse : une adresse finit dans les journaux et l'historique. */
public record UserSearchRequest(
        @NotBlank
        @Pattern(regexp = "^0[5-7][0-9]{8}$", message = "doit être un numéro de mobile marocain à 10 chiffres")
        String phoneNumber
) {
}
