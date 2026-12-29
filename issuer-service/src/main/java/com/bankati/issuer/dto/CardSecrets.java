package com.bankati.issuer.dto;

import java.time.YearMonth;

/** Montré uniquement au porteur de la carte, à sa demande. */
public record CardSecrets(String pan, YearMonth expiry, String cvv) {

    @Override
    public String toString() {
        return "CardSecrets[masqué]";
    }
}
