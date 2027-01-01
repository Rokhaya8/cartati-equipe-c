package com.bankati.issuer.clearing;

/** Types d'écart définis dans contracts/EVENEMENTS.md. */
public enum GapType {
    ABSENTE_EMETTEUR,
    ABSENTE_SWITCH,
    MONTANT_DIFFERENT,
    STATUT_DIFFERENT
}
