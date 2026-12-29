package com.bankati.issuer.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Décision de la banque pour un paiement. Un refus est enregistré aussi :
 * la même demande reçue une deuxième fois obtient la même réponse.
 */
@Entity
@Table(name = "authorizations")
public class Authorization {

    @Id
    private UUID id;

    @Column(name = "transaction_id", nullable = false, unique = true)
    private UUID transactionId;

    @Column(name = "request_hash", length = 64)
    private String requestHash;

    @Column(name = "card_id")
    private UUID cardId;

    @Column(name = "account_id")
    private UUID accountId;

    @Column(name = "masked_pan", length = 16)
    private String maskedPan;

    @Column(precision = 15, scale = 2)
    private BigDecimal amount;

    @Column(length = 3)
    private String currency;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private Channel channel;

    @Column(name = "merchant_id")
    private UUID merchantId;

    @Column(name = "merchant_name", length = 100)
    private String merchantName;

    @Column(name = "merchant_country", length = 2)
    private String merchantCountry;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "refusal_code", length = 30)
    private RefusalCode refusalCode;

    @Column(name = "authorization_code", length = 6)
    private String authorizationCode;

    @Column(name = "decided_at", nullable = false)
    private Instant decidedAt;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "cancellation_reason", length = 20)
    private CancellationReason cancellationReason;

    @Column(name = "captured_at")
    private Instant capturedAt;

    /** Journée de compensation, fixée par le switch. */
    @Column(name = "clearing_date")
    private LocalDate clearingDate;

    @Column(name = "refunded_total", nullable = false, precision = 15, scale = 2)
    private BigDecimal refundedTotal = BigDecimal.ZERO.setScale(2);

    @Version
    private Long version;

    protected Authorization() {
        // requis par JPA
    }

    public Authorization(UUID transactionId, String requestHash, BigDecimal amount, String currency, Channel channel,
                         UUID merchantId, String merchantName, String merchantCountry, Card card) {
        this.id = UUID.randomUUID();
        this.transactionId = transactionId;
        this.requestHash = requestHash;
        this.amount = amount;
        this.currency = currency;
        this.channel = channel;
        this.merchantId = merchantId;
        this.merchantName = merchantName;
        this.merchantCountry = merchantCountry;
        if (card != null) {
            this.cardId = card.getId();
            this.accountId = card.getAccountId();
            this.maskedPan = card.getMaskedPan();
        }
        // PostgreSQL garde les microsecondes. Sans cet arrondi, la même demande rejouée aurait une date différente.
        this.decidedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public void accept(String authorizationCode) {
        this.status = TransactionStatus.AUTORISEE;
        this.authorizationCode = authorizationCode;
    }

    public void refuse(RefusalCode code) {
        this.status = TransactionStatus.REFUSEE;
        this.refusalCode = code;
    }

    /** L'annulation est arrivée avant la demande. On retient l'identifiant : la demande sera ignorée. */
    public static Authorization cancelledBeforeRequest(UUID transactionId, CancellationReason reason) {
        Authorization authorization = new Authorization();
        authorization.id = UUID.randomUUID();
        authorization.transactionId = transactionId;
        authorization.decidedAt = Instant.now();
        authorization.cancel(reason);
        return authorization;
    }

    public void cancel(CancellationReason reason) {
        this.status = TransactionStatus.ANNULEE;
        this.cancellationReason = reason;
        this.cancelledAt = Instant.now();
    }

    public void capture(LocalDate clearingDate) {
        this.status = TransactionStatus.CAPTUREE;
        this.capturedAt = Instant.now();
        this.clearingDate = clearingDate;
    }

    public boolean isCaptured() {
        return capturedAt != null;
    }

    /** Ce que le commerçant peut encore rembourser. */
    public BigDecimal refundable() {
        return amount.subtract(refundedTotal);
    }

    /** Un remboursement partiel laisse le statut CAPTUREE. */
    public void refund(BigDecimal amount) {
        this.refundedTotal = refundedTotal.add(amount);
        if (refundable().signum() == 0) {
            this.status = TransactionStatus.REMBOURSEE;
        }
    }

    public boolean isCancelledBeforeRequest() {
        return requestHash == null;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public String getMaskedPan() {
        return maskedPan;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public Channel getChannel() {
        return channel;
    }

    public String getMerchantName() {
        return merchantName;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public RefusalCode getRefusalCode() {
        return refusalCode;
    }

    public String getAuthorizationCode() {
        return authorizationCode;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }

    public LocalDate getClearingDate() {
        return clearingDate;
    }

    public BigDecimal getRefundedTotal() {
        return refundedTotal;
    }
}
