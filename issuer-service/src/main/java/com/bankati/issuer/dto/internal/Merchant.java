package com.bankati.issuer.dto.internal;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record Merchant(
        @NotNull UUID merchantId,
        @NotBlank @Size(max = 100) String name,
        @NotNull @Pattern(regexp = "[A-Z]{2}") String country
) {
}
