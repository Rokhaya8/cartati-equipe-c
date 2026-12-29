package com.bankati.issuer.domain;

/**
 * BLOQUEE est réversible par le porteur. OPPOSEE (perte, vol) et CLOTUREE (le client n'en veut plus)
 * sont définitifs.
 */
public enum CardStatus {
    ACTIVE,
    BLOQUEE,
    OPPOSEE,
    CLOTUREE
}
