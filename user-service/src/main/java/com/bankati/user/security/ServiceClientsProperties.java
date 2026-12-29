package com.bankati.user.security;

import java.util.Map;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Services autorisés à demander un jeton, avec les seuls services qu'ils ont le droit d'appeler.
 */
@Validated
@ConfigurationProperties("bankati")
public record ServiceClientsProperties(@NotEmpty Map<String, @Valid Client> serviceClients) {

    public record Client(
            @NotNull @Size(min = 32, message = "le secret de chaque service doit faire au moins 32 caractères (voir .env)")
            String secret,
            @NotEmpty Set<String> audiences
    ) {
    }
}
