package com.bankati.user.domain;

/**
 * Profils de la banque.
 * <ul>
 *   <li>ADMIN : administre la plateforme, crée les agents.</li>
 *   <li>AGENT : travaille en agence, crée les clients.</li>
 *   <li>CLIENT : porteur de carte, accède à son espace.</li>
 *   <li>COMMERCANT : utilise le terminal et l'espace commerçant de l'équipe A.</li>
 *   <li>ENSEIGNANT : seul à pouvoir activer le mode panne du switch.</li>
 * </ul>
 */
public enum Role {
    ADMIN,
    AGENT,
    CLIENT,
    COMMERCANT,
    ENSEIGNANT
}
