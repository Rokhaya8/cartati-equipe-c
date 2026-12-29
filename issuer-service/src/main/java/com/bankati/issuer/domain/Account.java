package com.bankati.issuer.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Compte bancaire, ou réserve d'argent d'une carte prépayée.
 *
 * balance : argent réellement sur le compte. reserved : argent promis à des commerçants,
 * pas encore débité. Le client peut dépenser la différence (available).
 */
@Entity
@Table(name = "accounts")
public class Account {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 20)
    private AccountType type;

    /** Compte prépayé seulement. */
    @Enumerated(EnumType.STRING)
    @Column(name = "verification_level", length = 20)
    private VerificationLevel verificationLevel;

    @Column(name = "account_number", nullable = false, unique = true, length = 24)
    private String accountNumber;

    /** Identifiant du client dans user-service. */
    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "holder_name", nullable = false, length = 201)
    private String holderName;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal balance;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal reserved;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "closed_to_account_id")
    private UUID closedToAccountId;

    /** Empêche deux modifications simultanées de s'écraser. */
    @Version
    private Long version;

    protected Account() {
        // requis par JPA
    }

    public static Account open(String accountNumber, UUID ownerId, String holderName, BigDecimal initialDeposit,
                               UUID createdBy) {
        Account account = new Account();
        account.id = UUID.randomUUID();
        account.type = AccountType.COURANT;
        account.accountNumber = accountNumber;
        account.ownerId = ownerId;
        account.holderName = holderName;
        account.balance = initialDeposit;
        account.reserved = BigDecimal.ZERO.setScale(2);
        account.createdBy = createdBy;
        account.createdAt = Instant.now();
        return account;
    }

    /** La carte prépayée commence vide : l'argent arrive par des recharges. */
    public static Account openPrepaid(String accountNumber, UUID ownerId, String holderName, VerificationLevel level,
                                      UUID createdBy) {
        Account account = open(accountNumber, ownerId, holderName, BigDecimal.ZERO.setScale(2), createdBy);
        account.type = AccountType.PREPAYE;
        account.verificationLevel = level;
        return account;
    }

    public BigDecimal available() {
        return balance.subtract(reserved);
    }

    public boolean canReserve(BigDecimal amount) {
        return available().compareTo(amount) >= 0;
    }

    /** Met l'argent de côté. Il sera débité à la capture, ou rendu à l'annulation. */
    public void reserve(BigDecimal amount) {
        if (!canReserve(amount)) {
            throw new IllegalStateException("Disponible insuffisant sur le compte " + id);
        }
        this.reserved = reserved.add(amount);
    }

    /** Rend l'argent mis de côté quand le paiement est annulé. */
    public void release(BigDecimal amount) {
        if (reserved.compareTo(amount) < 0) {
            throw new IllegalStateException("Libération supérieure au montant réservé sur le compte " + id);
        }
        this.reserved = reserved.subtract(amount);
    }

    /** L'argent mis de côté part vraiment chez le commerçant. */
    public void debitReserved(BigDecimal amount) {
        release(amount);
        this.balance = balance.subtract(amount);
    }

    public void credit(BigDecimal amount) {
        this.balance = balance.add(amount);
    }

    /** Virement vers un autre compte du client. L'argent déjà réservé n'est pas touché. */
    public void withdraw(BigDecimal amount) {
        if (!canReserve(amount)) {
            throw new IllegalStateException("Disponible insuffisant sur le compte " + id);
        }
        this.balance = balance.subtract(amount);
    }

    public void verifyIdentity() {
        this.verificationLevel = VerificationLevel.VERIFIEE;
    }

    /** Définitif. Le compte doit être vide : son solde part d'abord vers target. */
    public void close(UUID target) {
        this.closedAt = Instant.now();
        this.closedToAccountId = target;
    }

    public boolean isClosed() {
        return closedAt != null;
    }

    public UUID getClosedToAccountId() {
        return closedToAccountId;
    }

    public AccountType getType() {
        return type;
    }

    public VerificationLevel getVerificationLevel() {
        return verificationLevel;
    }

    public UUID getId() {
        return id;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getHolderName() {
        return holderName;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public BigDecimal getReserved() {
        return reserved;
    }
}
