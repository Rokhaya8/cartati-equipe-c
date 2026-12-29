package com.bankati.issuer.domain;

public enum AuthenticationStatus {
    /** Code envoyé, pas encore saisi. */
    EN_ATTENTE,
    /** Bon code saisi. */
    VALIDEE,
    /** Trois codes faux. */
    ECHOUEE,
    /** A déjà servi à une autorisation : elle ne sert pas deux fois. */
    UTILISEE,
    /** Carte refusée, aucun code envoyé. */
    REFUSEE
}
