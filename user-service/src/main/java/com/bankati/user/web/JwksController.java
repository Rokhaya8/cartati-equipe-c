package com.bankati.user.web;

import java.util.Map;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * Distribue la clé PUBLIQUE. Les autres services s'en servent pour vérifier les jetons.
 */
@RestController
@Tag(name = "Authentification")
public class JwksController {

    private final Map<String, Object> publicKeys;

    public JwksController(RSAKey signingKey) {
        this.publicKeys = new JWKSet(signingKey.toPublicJWK()).toJSONObject();
    }

    @GetMapping("/.well-known/jwks.json")
    @SecurityRequirements
    @Operation(summary = "Clés publiques de vérification des jetons")
    public Map<String, Object> jwks() {
        return publicKeys;
    }
}
