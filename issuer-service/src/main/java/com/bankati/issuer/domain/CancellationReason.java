package com.bankati.issuer.domain;

public enum CancellationReason {
    /** B n'a pas reçu notre réponse à temps. */
    TIMEOUT,
    COMMERCANT,
    ABANDON_CLIENT
}
