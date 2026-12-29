package com.bankati.user.security;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

@Validated
@ConfigurationProperties("bankati.jwt")
public record JwtProperties(
        @NotBlank(message = "JWT_PRIVATE_KEY doit être défini (voir README)") String privateKey,
        @NotNull Duration userTokenTtl,
        @NotNull Duration serviceTokenTtl
) {
}
