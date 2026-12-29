package com.bankati.issuer.domain;

import java.math.BigDecimal;

/** Centimes (entier) dans les messages, BigDecimal dans le code. Jamais de double. */
public final class Money {

    private Money() {
    }

    public static BigDecimal fromCents(long cents) {
        return BigDecimal.valueOf(cents, 2);
    }

    /** Échoue si le montant a plus de 2 décimales, au lieu d'arrondir en silence. */
    public static long toCents(BigDecimal amount) {
        return amount.movePointRight(2).longValueExact();
    }
}
