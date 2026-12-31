package com.bankati.issuer.clearing;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.bankati.issuer.domain.Money;

/** Fichier montré à l'agent. Montants en centimes. Les écarts du rapprochement arrivent avec CFL-73. */
public record ClearingFileView(UUID fileId, LocalDate clearingDate, ClearingFileStatus status, String rejectionReason,
                               Integer lineCount, Long capturesTotal, Long refundsTotal, Instant comparedAt) {

    public static ClearingFileView of(ClearingFile f) {
        return new ClearingFileView(f.getId(), f.getClearingDate(), f.getStatus(), f.getRejectionReason(),
                f.getLineCount(), cents(f.getCapturesTotal()), cents(f.getRefundsTotal()), f.getComparedAt());
    }

    private static Long cents(BigDecimal amount) {
        return amount == null ? null : Money.toCents(amount);
    }
}
