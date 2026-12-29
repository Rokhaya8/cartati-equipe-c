package com.bankati.issuer.domain;

import java.math.BigDecimal;
import java.time.Duration;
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
 * Étape OTP d'un paiement en ligne. Elle est liée à une transaction, un montant et un commerçant :
 * un code validé pour 100 DH chez Maroua ne permet pas de payer 5 000 DH ailleurs.
 */
@Entity
@Table(name = "payment_authentications")
public class PaymentAuthentication {

    @Id
    private UUID id;

    @Column(name = "transaction_id", nullable = false, unique = true)
    private UUID transactionId;

    @Column(name = "request_hash", nullable = false, length = 64)
    private String requestHash;

    @Column(name = "card_id")
    private UUID cardId;

    @Column(name = "masked_pan", length = 16)
    private String maskedPan;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(name = "merchant_id", nullable = false)
    private UUID merchantId;

    @Column(name = "merchant_name", nullable = false, length = 100)
    private String merchantName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AuthenticationStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "refusal_code", length = 30)
    private RefusalCode refusalCode;

    @Column(name = "otp_hash", length = 64)
    private String otpHash;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "expires_at")
    private Instant expiresAt;

    @Column(name = "validated_at")
    private Instant validatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    private Long version;

    protected PaymentAuthentication() {
        // requis par JPA
    }

    private static PaymentAuthentication create(UUID id, UUID transactionId, String requestHash, BigDecimal amount,
                                                UUID merchantId, String merchantName) {
        PaymentAuthentication authentication = new PaymentAuthentication();
        authentication.id = id;
        authentication.transactionId = transactionId;
        authentication.requestHash = requestHash;
        authentication.amount = amount;
        authentication.merchantId = merchantId;
        authentication.merchantName = merchantName;
        authentication.createdAt = Instant.now();
        return authentication;
    }

    public static PaymentAuthentication refused(UUID transactionId, String requestHash, BigDecimal amount,
                                                UUID merchantId, String merchantName, RefusalCode code) {
        PaymentAuthentication authentication =
                create(UUID.randomUUID(), transactionId, requestHash, amount, merchantId, merchantName);
        authentication.status = AuthenticationStatus.REFUSEE;
        authentication.refusalCode = code;
        return authentication;
    }

    public static PaymentAuthentication otpSent(UUID id, UUID transactionId, String requestHash, BigDecimal amount,
                                                UUID merchantId, String merchantName, Card card, String otpHash,
                                                Duration validity) {
        PaymentAuthentication authentication = create(id, transactionId, requestHash, amount, merchantId, merchantName);
        authentication.status = AuthenticationStatus.EN_ATTENTE;
        authentication.cardId = card.getId();
        authentication.maskedPan = card.getMaskedPan();
        authentication.otpHash = otpHash;
        authentication.expiresAt = authentication.createdAt.plus(validity);
        return authentication;
    }

    public boolean isWaitingForCode() {
        return status == AuthenticationStatus.EN_ATTENTE && Instant.now().isBefore(expiresAt);
    }

    public void acceptCode() {
        this.status = AuthenticationStatus.VALIDEE;
        this.validatedAt = Instant.now();
        this.otpHash = null;
    }

    public void rejectCode(int maxAttempts) {
        this.attempts++;
        if (attempts >= maxAttempts) {
            this.status = AuthenticationStatus.ECHOUEE;
            this.otpHash = null;
        }
    }

    /** Vrai si le code a été validé pour exactement ce paiement, il y a peu de temps. */
    public boolean allows(UUID transactionId, BigDecimal amount, UUID merchantId, Duration useWithin) {
        return status == AuthenticationStatus.VALIDEE
                && this.transactionId.equals(transactionId)
                && this.amount.compareTo(amount) == 0
                && this.merchantId.equals(merchantId)
                && Instant.now().isBefore(validatedAt.plus(useWithin));
    }

    public void markUsed() {
        this.status = AuthenticationStatus.UTILISEE;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public UUID getCardId() {
        return cardId;
    }

    public String getMaskedPan() {
        return maskedPan;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getMerchantName() {
        return merchantName;
    }

    public AuthenticationStatus getStatus() {
        return status;
    }

    public RefusalCode getRefusalCode() {
        return refusalCode;
    }

    public String getOtpHash() {
        return otpHash;
    }

    public int getAttempts() {
        return attempts;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }
}
