package com.bankati.user.dto;

import jakarta.validation.constraints.NotBlank;

public record ServiceTokenRequest(
        @NotBlank String clientId,
        @NotBlank String clientSecret,
        @NotBlank String audience
) {
    @Override
    public String toString() {
        return "ServiceTokenRequest[clientId=" + clientId + ", audience=" + audience + "]";
    }
}
