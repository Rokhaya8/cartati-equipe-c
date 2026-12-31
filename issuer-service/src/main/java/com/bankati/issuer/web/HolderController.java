package com.bankati.issuer.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.issuer.dto.CardResponse;
import com.bankati.issuer.dto.CardSecrets;
import com.bankati.issuer.phone.SimulatedPhone;
import com.bankati.issuer.service.CardService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Application du porteur. L'identité vient toujours du jeton, jamais d'un paramètre :
 * un client ne peut pas demander les données d'un autre.
 */
@RestController
@RequestMapping("/api/issuer/me")
@PreAuthorize("hasRole('CLIENT')")
@Tag(name = "Porteur de carte")
public class HolderController {

    private final CardService cardService;
    private final SimulatedPhone phone;

    public HolderController(CardService cardService, SimulatedPhone phone) {
        this.cardService = cardService;
        this.phone = phone;
    }

    @GetMapping("/cards")
    @Operation(summary = "Mes cartes, numéros masqués")
    public List<CardResponse> cards(@AuthenticationPrincipal Jwt client) {
        return cardService.findByOwner(id(client));
    }

    /**
     * Numéro complet, expiration et CVV, uniquement pour le propriétaire de la carte.
     * Cache-Control: no-store empêche le navigateur ou un proxy de garder une copie.
     */
    @PostMapping("/cards/{cardId}/reveal")
    @Operation(summary = "Afficher le numéro complet et le CVV de ma carte")
    public ResponseEntity<CardSecrets> reveal(@AuthenticationPrincipal Jwt client, @PathVariable UUID cardId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cardService.reveal(cardId, id(client)));
    }

    @GetMapping("/sms")
    @Operation(summary = "Téléphone simulé : mes derniers SMS")
    public List<SimulatedPhone.Sms> sms(@AuthenticationPrincipal Jwt client) {
        return phone.read(id(client));
    }

    private static UUID id(Jwt client) {
        return UUID.fromString(client.getSubject());
    }
}