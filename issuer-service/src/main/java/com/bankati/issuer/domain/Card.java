package com.bankati.issuer.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import com.bankati.issuer.exception.BusinessException;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Carte bancaire. Le numéro n'existe ici que chiffré ; le CVV n'est stocké nulle part.
 */
@Entity
@Table(name = "cards")
public class Card {

    @Id
    private UUID id;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CardType type;

    @Column(name = "pan_encrypted", nullable = false, length = 200)
    private String panEncrypted;

    @Column(name = "pan_fingerprint", nullable = false, unique = true, length = 64)
    private String panFingerprint;

    @Column(name = "masked_pan", nullable = false, length = 16)
    private String maskedPan;

    /** Mois d'expiration, au format 2029-05. */
    @Column(nullable = false, length = 7)
    private String expiry;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CardStatus status;

    @Column(name = "daily_limit", nullable = false, precision = 15, scale = 2)
    private BigDecimal dailyLimit;

    @Column(name = "monthly_limit", nullable = false, precision = 15, scale = 2)
    private BigDecimal monthlyLimit;

    /** Carte virtuelle : total de tous ses paiements. Les quatre champs sont vides pour les autres cartes. */
    @Column(name = "max_amount", updatable = false, precision = 15, scale = 2)
    private BigDecimal maxAmount;

    @Column(name = "expires_at", updatable = false)
    private Instant expiresAt;

    @Column(name = "single_use", updatable = false)
    private Boolean singleUse;

    @Column(name = "single_merchant", updatable = false)
    private Boolean singleMerchant;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    private Long version;

    protected Card() {
        // requis par JPA
    }

    public static Card issue(UUID id, CardType type, UUID accountId, String panEncrypted, String panFingerprint, String maskedPan,
                             YearMonth expiry, BigDecimal dailyLimit, BigDecimal monthlyLimit, UUID createdBy) {
        Card card = new Card();
        card.id = id;
        card.accountId = accountId;
        card.type = type;
        card.panEncrypted = panEncrypted;
        card.panFingerprint = panFingerprint;
        card.maskedPan = maskedPan;
        card.expiry = expiry.toString();
        card.status = CardStatus.ACTIVE;
        card.dailyLimit = dailyLimit;
        card.monthlyLimit = monthlyLimit;
        card.createdBy = createdBy;
        card.createdAt = Instant.now();
        return card;
    }

    /** Règles d'une carte virtuelle. Elles ne changent plus après la création. */
    public void restrict(BigDecimal maxAmount, Instant expiresAt, boolean singleUse, boolean singleMerchant) {
        this.maxAmount = maxAmount;
        this.expiresAt = expiresAt;
        this.singleUse = singleUse;
        this.singleMerchant = singleMerchant;
    }

    public boolean isVirtual() {
        return type == CardType.VIRTUELLE;
    }

    /**
     * Raison de refuser la carte elle-même, sans regarder l'argent.
     *
     * @param receivedAt moment où la demande est arrivée. Une carte qui expire pendant le traitement est acceptée.
     */
    public Optional<RefusalCode> refusalReason(Instant receivedAt) {
        if (status != CardStatus.ACTIVE) {
            return Optional.of(RefusalCode.CARTE_BLOQUEE);
        }
        // Une carte reste valable jusqu'au dernier jour de son mois d'expiration.
        if (YearMonth.from(receivedAt.atOffset(ZoneOffset.UTC)).isAfter(getExpiry())) {
            return Optional.of(RefusalCode.CARTE_EXPIREE);
        }
        if (isVirtual() && !receivedAt.isBefore(expiresAt)) {
            return Optional.of(RefusalCode.CARTE_EXPIREE);
        }
        return Optional.empty();
    }

    public void block() {
        requireNotOpposed();
        this.status = CardStatus.BLOQUEE;
    }

    public void unblock() {
        requireNotOpposed();
        this.status = CardStatus.ACTIVE;
    }

    public void oppose() {
        requireNotClosed();
        this.status = CardStatus.OPPOSEE;
    }

    public void changeLimits(BigDecimal dailyLimit, BigDecimal monthlyLimit) {
        requireNotOpposed();
        this.dailyLimit = dailyLimit;
        this.monthlyLimit = monthlyLimit;
    }

    /** Possible aussi après une opposition : le client récupère l'argent d'une carte prépayée volée. */
    public void close() {
        this.status = CardStatus.CLOTUREE;
    }

    private void requireNotClosed() {
        if (status == CardStatus.CLOTUREE) {
            throw BusinessException.conflict("CARD_CLOSED", "Une carte clôturée ne peut plus changer d'état");
        }
    }

    private void requireNotOpposed() {
        requireNotClosed();
        if (status == CardStatus.OPPOSEE) {
            throw BusinessException.conflict("CARD_OPPOSED", "Une carte mise en opposition ne peut plus changer d'état");
        }
    }

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public CardType getType() {
        return type;
    }

    public String getPanEncrypted() {
        return panEncrypted;
    }

    public String getMaskedPan() {
        return maskedPan;
    }

    public YearMonth getExpiry() {
        return YearMonth.parse(expiry);
    }

    public CardStatus getStatus() {
        return status;
    }

    public BigDecimal getDailyLimit() {
        return dailyLimit;
    }

    public BigDecimal getMonthlyLimit() {
        return monthlyLimit;
    }

    public BigDecimal getMaxAmount() {
        return maxAmount;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public boolean isSingleUse() {
        return Boolean.TRUE.equals(singleUse);
    }

    public boolean isSingleMerchant() {
        return Boolean.TRUE.equals(singleMerchant);
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
