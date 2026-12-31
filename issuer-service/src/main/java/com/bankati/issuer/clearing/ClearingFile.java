package com.bankati.issuer.clearing;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Fichier de compensation annoncé par le switch, puis importé ou rejeté. */
@Entity
@Table(name = "clearing_files")
public class ClearingFile {

    /** Plus long qu'un téléchargement : le même fichier n'est jamais importé deux fois en même temps. */
    private static final Duration IMPORTING = Duration.ofSeconds(20);

    @Id
    private UUID id;

    @Column(name = "clearing_date", nullable = false)
    private LocalDate clearingDate;

    @Column(nullable = false, length = 64)
    private String sha256;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ClearingFileStatus status;

    @Column(name = "rejection_reason", length = 200)
    private String rejectionReason;

    @Column(columnDefinition = "text")
    private String content;

    @Column(name = "line_count")
    private Integer lineCount;

    @Column(name = "captures_total", precision = 15, scale = 2)
    private BigDecimal capturesTotal;

    @Column(name = "refunds_total", precision = 15, scale = 2)
    private BigDecimal refundsTotal;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;

    @Column(name = "announced_at", nullable = false, updatable = false)
    private Instant announcedAt;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "compared_at")
    private Instant comparedAt;

    protected ClearingFile() {
        // requis par JPA
    }

    public ClearingFile(UUID id, LocalDate clearingDate, String sha256) {
        this.id = id;
        this.clearingDate = clearingDate;
        this.sha256 = sha256;
        this.status = ClearingFileStatus.A_IMPORTER;
        this.announcedAt = Instant.now();
        this.nextAttemptAt = announcedAt;
    }

    public boolean isDue(Instant now) {
        return status == ClearingFileStatus.A_IMPORTER && !nextAttemptAt.isAfter(now);
    }

    public void importing() {
        this.attempts++;
        this.nextAttemptAt = Instant.now().plus(IMPORTING);
    }

    /** Le switch ne répond pas : nouvel essai après 1, 2, 4 puis 8 secondes, ensuite toutes les 60 secondes. */
    public void downloadFailed() {
        this.nextAttemptAt = Instant.now().plusSeconds(attempts <= 4 ? 1L << (attempts - 1) : 60);
    }

    public void imported(String content, int lineCount, BigDecimal capturesTotal, BigDecimal refundsTotal) {
        this.status = ClearingFileStatus.IMPORTE;
        this.content = content;
        this.lineCount = lineCount;
        this.capturesTotal = capturesTotal;
        this.refundsTotal = refundsTotal;
        this.processedAt = Instant.now();
    }

    public void rejected(String reason) {
        this.status = ClearingFileStatus.REJETE;
        this.rejectionReason = reason;
        this.processedAt = Instant.now();
    }

    /** Un agent redemande un fichier refusé, par exemple s'il a été abîmé pendant le téléchargement. */
    public void tryAgain() {
        this.status = ClearingFileStatus.A_IMPORTER;
        this.rejectionReason = null;
        this.processedAt = null;
        this.attempts = 0;
        this.nextAttemptAt = Instant.now();
    }

    public void compared() {
        this.comparedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public LocalDate getClearingDate() {
        return clearingDate;
    }

    public String getSha256() {
        return sha256;
    }

    public ClearingFileStatus getStatus() {
        return status;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }

    public String getContent() {
        return content;
    }

    public Integer getLineCount() {
        return lineCount;
    }

    public BigDecimal getCapturesTotal() {
        return capturesTotal;
    }

    public BigDecimal getRefundsTotal() {
        return refundsTotal;
    }

    public Instant getComparedAt() {
        return comparedAt;
    }
}
