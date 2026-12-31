package com.bankati.issuer.clearing;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.bankati.issuer.domain.Money;

/** Fichier et écarts montrés à l'agent. Montants en centimes. */
public record ClearingFileView(UUID fileId, LocalDate clearingDate, ClearingFileStatus status, String rejectionReason,
                               Integer lineCount, Long capturesTotal, Long refundsTotal, Instant comparedAt,
                               List<Gap> gaps) {

    /** switchAmount est absent si le switch ne connaît pas l'opération, issuerAmount si la banque ne la connaît pas. */
    public record Gap(UUID operationId, UUID transactionId, GapType type, Long switchAmount, Long issuerAmount) {
    }

    public static ClearingFileView of(ClearingFile f, List<ReconciliationGap> gaps) {
        return new ClearingFileView(f.getId(), f.getClearingDate(), f.getStatus(), f.getRejectionReason(),
                f.getLineCount(), cents(f.getCapturesTotal()), cents(f.getRefundsTotal()), f.getComparedAt(),
                gaps.stream().map(g -> new Gap(g.getOperationId(), g.getTransactionId(), g.getType(),
                        cents(g.getSwitchAmount()), cents(g.getIssuerAmount()))).toList());
    }

    private static Long cents(BigDecimal amount) {
        return amount == null ? null : Money.toCents(amount);
    }
}
