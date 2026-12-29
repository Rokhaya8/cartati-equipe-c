package com.bankati.issuer.dto.internal;

import java.time.YearMonth;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Paiement par téléphone. Le switch a déjà vérifié le cryptogramme. Il n'y a pas de CVV. */
public record ResolvedWalletPayment(
        @NotNull @Pattern(regexp = "[0-9]{16}") String pan,
        @NotNull YearMonth expiry
) implements PaymentMethod {

    @Override
    public String toString() {
        return "ResolvedWalletPayment[masqué]";
    }
}
