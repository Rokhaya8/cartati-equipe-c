package com.bankati.issuer.dto.internal;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

public record AuthenticatedPayment(@NotNull UUID authenticationId) implements PaymentMethod {
}
