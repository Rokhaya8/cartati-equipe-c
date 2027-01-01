package com.bankati.issuer.clearing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Différence entre le fichier du switch et les opérations de la banque. Elle est montrée, jamais corrigée seule. */
@Entity
@Table(name = "reconciliation_gaps")
public class ReconciliationGap {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "file_id", nullable = false)
    private UUID fileId;

    @Column(name = "operation_id", nullable = false)
    private UUID operationId;

    @Column(name = "transaction_id", nullable = false)
    private UUID transactionId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private GapType type;

    @Column(name = "switch_amount", precision = 15, scale = 2)
    private BigDecimal switchAmount;

    @Column(name = "issuer_amount", precision = 15, scale = 2)
    private BigDecimal issuerAmount;

    @Column(name = "detected_at", nullable = false)
    private Instant detectedAt;

    protected ReconciliationGap() {
        // requis par JPA
    }

    public ReconciliationGap(UUID fileId, UUID operationId, UUID transactionId, GapType type, BigDecimal switchAmount,
                             BigDecimal issuerAmount) {
        this.fileId = fileId;
        this.operationId = operationId;
        this.transactionId = transactionId;
        this.type = type;
        this.switchAmount = switchAmount;
        this.issuerAmount = issuerAmount;
        this.detectedAt = Instant.now();
    }

    public UUID getFileId() {
        return fileId;
    }

    public UUID getOperationId() {
        return operationId;
    }

    public UUID getTransactionId() {
        return transactionId;
    }

    public GapType getType() {
        return type;
    }

    public BigDecimal getSwitchAmount() {
        return switchAmount;
    }

    public BigDecimal getIssuerAmount() {
        return issuerAmount;
    }
}
