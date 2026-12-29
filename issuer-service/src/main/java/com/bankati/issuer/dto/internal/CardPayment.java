package com.bankati.issuer.dto.internal;

import java.time.YearMonth;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record CardPayment(
        @NotNull @Pattern(regexp = "[0-9]{16}") String pan,
        @NotNull YearMonth expiry,
        @NotNull @Pattern(regexp = "[0-9]{3}") String cvv
) implements PaymentMethod {

    /** Indispensable : le toString automatique d'un record afficherait le numéro et le CVV dans les logs. */
    @Override
    public String toString() {
        return "CardPayment[masqué]";
    }
}
