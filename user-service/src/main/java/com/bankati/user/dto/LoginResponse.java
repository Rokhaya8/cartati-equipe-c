package com.bankati.user.dto;

import java.util.UUID;

import com.bankati.user.domain.Role;

/**
 * Réponse à une connexion réussie.
 *
 * @param passwordChangeRequired si vrai, le jeton ne permet que de changer le mot de passe
 * @param accessToken            jeton signé, à renvoyer dans l'en-tête Authorization: Bearer
 * @param expiresIn              durée du jeton en secondes
 */
public record LoginResponse(
        UUID userId,
        Role role,
        boolean passwordChangeRequired,
        String accessToken,
        String tokenType,
        long expiresIn
) {
    /** Le jeton ne doit pas apparaître dans un log, même par accident. */
    @Override
    public String toString() {
        return "LoginResponse[userId=" + userId + ", role=" + role + "]";
    }
}
