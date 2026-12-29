package com.bankati.issuer.domain;

/** Codes de refus communs. SUSPICION_FRAUDE et BANQUE_INDISPONIBLE sont décidés par l'équipe B. */
public enum RefusalCode {
    SOLDE_INSUFFISANT,
    CARTE_BLOQUEE,
    CARTE_EXPIREE,
    PLAFOND_DEPASSE,
    OTP_INVALIDE,
    SUSPICION_FRAUDE,
    BANQUE_INDISPONIBLE,
    CARTE_INVALIDE
}
