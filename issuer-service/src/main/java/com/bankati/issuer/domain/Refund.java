package com.bankati.issuer.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Remboursement crédité au client. L'identifiant vient de l'équipe A. */
@Entity
@Table(name = "refunds")
public class Refund {

    @Id
    private UUID id;

    @Column(name = "transaction_id", nullable = false, updatable = false)
    private UUID transactionId;

    @Column(nullable = false, updatable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "credited_account_id", nullable = false, updatable = false)
    private UUID creditedAccountId;

    @Column(name = "clearing_date", nullable = false, updatable = false)
    private LocalDate clearingDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Refund() {
        // requis par JPA
    }

    public Refund(UUID id, UUID transactionId, BigDecimal amount, UUID creditedAccountId, LocalDate clearingDate) {
        this.id = id;
        this.transactionId = transactionId;
        this.amount = amount;
        this.creditedAccountId = creditedAccountId;
        this.clearingDate = clearingDate;
        this.createdAt = Instant.now();
    }

    public boolean isSame(UUID transactionId, BigDecimal amount) {
        return this.transactionId.equals(transactionId) && this.amount.compareTo(amount) == 0;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDate getClearingDate() {
        return clearingDate;
    }
}
