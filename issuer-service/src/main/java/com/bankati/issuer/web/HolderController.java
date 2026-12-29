package com.bankati.issuer.web;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.issuer.phone.SimulatedPhone;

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

    private final SimulatedPhone phone;

    public HolderController(SimulatedPhone phone) {
        this.phone = phone;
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
