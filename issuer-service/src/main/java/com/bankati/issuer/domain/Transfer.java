package com.bankati.issuer.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Argent déplacé vers une carte prépayée (recharge) ou depuis celle-ci (clôture). */
@Entity
@Table(name = "transfers")
public class Transfer {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private TransferType type;

    @Column(name = "card_id", nullable = false, updatable = false)
    private UUID cardId;

    /** null : espèces déposées au guichet. */
    @Column(name = "from_account_id", updatable = false)
    private UUID fromAccountId;

    @Column(name = "to_account_id", nullable = false, updatable = false)
    private UUID toAccountId;

    @Column(nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Transfer() {
        // requis par JPA
    }

    public Transfer(UUID id, TransferType type, UUID cardId, UUID fromAccountId, UUID toAccountId, BigDecimal amount,
                    UUID createdBy) {
        this.id = id;
        this.type = type;
        this.cardId = cardId;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.amount = amount;
        this.createdBy = createdBy;
        this.createdAt = Instant.now();
    }

    public boolean isSameTopUp(UUID cardId, UUID fromAccountId, BigDecimal amount) {
        return type == TransferType.RECHARGE && this.cardId.equals(cardId)
                && Objects.equals(this.fromAccountId, fromAccountId) && this.amount.compareTo(amount) == 0;
    }

    public UUID getId() {
        return id;
    }

    public TransferType getType() {
        return type;
    }

    public UUID getCardId() {
        return cardId;
    }

    public UUID getFromAccountId() {
        return fromAccountId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
