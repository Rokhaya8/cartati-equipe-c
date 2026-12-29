package com.bankati.issuer.domain;

/** Statuts communs aux trois équipes. */
public enum TransactionStatus {
    EN_ATTENTE,
    AUTORISEE,
    REFUSEE,
    ANNULEE,
    CAPTUREE,
    REMBOURSEE
}
