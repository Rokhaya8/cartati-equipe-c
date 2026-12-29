package com.bankati.issuer.wallet;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Une carte ajoutée à un téléphone. */
@Entity
@Table(name = "wallet_tokens")
public class WalletToken {

    private static final int MAX_DELAY_SECONDS = 60;

    @Id
    @Column(length = 28)
    private String token;

    @Column(name = "card_id", nullable = false, updatable = false)
    private UUID cardId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "removed_at")
    private Instant removedAt;

    /** Moment où l'équipe B a confirmé l'effacement du numéro. */
    @Column(name = "erased_at")
    private Instant erasedAt;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;

    protected WalletToken() {
        // requis par JPA
    }

    public WalletToken(String token, UUID cardId) {
        this.token = token;
        this.cardId = cardId;
        this.createdAt = Instant.now();
    }

    /** La banque refuse ce téléphone dès maintenant. L'effacement chez B suit. */
    public void remove() {
        this.removedAt = Instant.now();
        this.nextAttemptAt = removedAt;
    }

    public void erased() {
        this.erasedAt = Instant.now();
    }

    /** Nouvel essai après 1, 2, 4, 8... secondes, puis toutes les 60 secondes. */
    public void eraseFailed() {
        this.nextAttemptAt = Instant.now().plusSeconds(Math.min(MAX_DELAY_SECONDS, 1L << Math.min(attempts, 6)));
        this.attempts++;
    }

    public String getToken() {
        return token;
    }
}
