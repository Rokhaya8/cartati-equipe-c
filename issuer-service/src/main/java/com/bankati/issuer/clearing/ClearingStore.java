package com.bankati.issuer.clearing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.client.ClearingFileAnnounce;
import com.bankati.issuer.domain.Authorization;
import com.bankati.issuer.domain.Refund;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.repository.AuthorizationRepository;
import com.bankati.issuer.repository.RefundRepository;

/** Fichiers de compensation et écarts. Transactions courtes, sans appel réseau. */
@Component
public class ClearingStore {

    private static final Logger log = LoggerFactory.getLogger(ClearingStore.class);
    private static final Limit BATCH = Limit.of(10);

    private final ClearingFileRepository files;
    private final ReconciliationGapRepository gaps;
    private final AuthorizationRepository authorizations;
    private final RefundRepository refunds;

    public ClearingStore(ClearingFileRepository files, ReconciliationGapRepository gaps,
                         AuthorizationRepository authorizations, RefundRepository refunds) {
        this.files = files;
        this.gaps = gaps;
        this.authorizations = authorizations;
        this.refunds = refunds;
    }

    /** Un fichier annoncé deux fois n'est enregistré qu'une fois. */
    @Transactional
    public boolean announce(ClearingFileAnnounce announce) {
        if (files.existsById(announce.fileId())) {
            return false;
        }
        files.save(new ClearingFile(announce.fileId(), announce.clearingDate(), announce.sha256()));
        log.info("Fichier de compensation annoncé id={} journée={}", announce.fileId(), announce.clearingDate());
        return true;
    }

    /** Demande d'un agent : un fichier déjà refusé est repris depuis le début. */
    @Transactional
    public boolean requestAgain(ClearingFileAnnounce announce) {
        ClearingFile known = files.findByIdForUpdate(announce.fileId()).orElse(null);
        if (known == null) {
            return announce(announce);
        }
        if (known.getStatus() != ClearingFileStatus.REJETE) {
            return false;
        }
        known.tryAgain();
        return true;
    }

    @Transactional(readOnly = true)
    public List<UUID> due() {
        return files.findDue(Instant.now(), BATCH);
    }

    @Transactional
    public Optional<ClearingFile> startImport(UUID id) {
        Optional<ClearingFile> due = files.findByIdForUpdate(id).filter(f -> f.isDue(Instant.now()));
        due.ifPresent(ClearingFile::importing);
        return due;
    }

    @Transactional
    public void downloadFailed(UUID id) {
        files.findByIdForUpdate(id).orElseThrow().downloadFailed();
    }

    @Transactional
    public void rejected(UUID id, String reason) {
        files.findByIdForUpdate(id).orElseThrow().rejected(reason);
        log.error("Fichier de compensation refusé id={} : {}", id, reason);
    }

    /** Import et première comparaison ensemble : un fichier importé a toujours été comparé. */
    @Transactional
    public void imported(UUID id, String content, ClearingContent parsed) {
        ClearingFile file = files.findByIdForUpdate(id).orElseThrow();
        file.imported(content, parsed.lines().size(), parsed.capturesTotal(), parsed.refundsTotal());
        compare(file, parsed);
    }

    /** Refait la comparaison, par exemple quand une opération en retard est arrivée depuis. */
    @Transactional
    public void compareAgain(UUID id) {
        ClearingFile file = files.findByIdForUpdate(id)
                .orElseThrow(() -> BusinessException.notFound("Fichier de compensation introuvable"));
        if (file.getStatus() != ClearingFileStatus.IMPORTE) {
            throw BusinessException.conflict("FILE_NOT_IMPORTED", "Seul un fichier importé peut être comparé");
        }
        compare(file, ClearingContent.parse(file.getContent(), file.getId(), file.getClearingDate()));
    }

    /**
     * Ligne par ligne, dans les deux sens. Comparer seulement les totaux ne suffit pas :
     * une opération de 50 DH en trop et une autre de 50 DH oubliée donnent le même total.
     */
    private void compare(ClearingFile file, ClearingContent parsed) {
        Map<UUID, Authorization> payments = authorizations.findByTransactionIdIn(idsOf(parsed, OperationType.CAPTURE))
                .stream().collect(Collectors.toMap(Authorization::getTransactionId, Function.identity()));
        Map<UUID, Refund> credited = refunds.findAllById(idsOf(parsed, OperationType.REMBOURSEMENT))
                .stream().collect(Collectors.toMap(Refund::getId, Function.identity()));
        List<ReconciliationGap> found = new ArrayList<>();
        Set<UUID> inFile = new HashSet<>();
        for (ClearingContent.Line line : parsed.lines()) {
            inFile.add(line.operationId());
            BigDecimal ours;
            if (line.type() == OperationType.CAPTURE) {
                Authorization payment = payments.get(line.operationId());
                if (payment != null && !payment.isCaptured()) {
                    found.add(gap(file, line, GapType.STATUT_DIFFERENT, payment.getAmount()));
                    continue;
                }
                ours = payment == null ? null : payment.getAmount();
            } else {
                Refund refund = credited.get(line.operationId());
                ours = refund == null ? null : refund.getAmount();
            }
            if (ours == null) {
                found.add(gap(file, line, GapType.ABSENTE_EMETTEUR, null));
            } else if (ours.compareTo(line.amount()) != 0) {
                found.add(gap(file, line, GapType.MONTANT_DIFFERENT, ours));
            }
        }
        authorizations.findByClearingDate(file.getClearingDate()).stream()
                .filter(a -> !inFile.contains(a.getTransactionId()))
                .map(a -> new ReconciliationGap(file.getId(), a.getTransactionId(), a.getTransactionId(),
                        GapType.ABSENTE_SWITCH, null, a.getAmount()))
                .forEach(found::add);
        refunds.findByClearingDate(file.getClearingDate()).stream()
                .filter(r -> !inFile.contains(r.getId()))
                .map(r -> new ReconciliationGap(file.getId(), r.getId(), r.getTransactionId(),
                        GapType.ABSENTE_SWITCH, null, r.getAmount()))
                .forEach(found::add);
        gaps.deleteByFile(file.getId());
        gaps.saveAll(found);
        file.compared();
        if (found.isEmpty()) {
            log.info("Rapprochement du {} : {} lignes, aucun écart", file.getClearingDate(), parsed.lines().size());
        } else {
            log.warn("Rapprochement du {} : {} écart(s) à examiner", file.getClearingDate(), found.size());
        }
    }

    private static ReconciliationGap gap(ClearingFile file, ClearingContent.Line line, GapType type, BigDecimal ours) {
        return new ReconciliationGap(file.getId(), line.operationId(), line.transactionId(), type, line.amount(), ours);
    }

    private static List<UUID> idsOf(ClearingContent content, OperationType type) {
        return content.lines().stream().filter(l -> l.type() == type).map(ClearingContent.Line::operationId).toList();
    }

    @Transactional(readOnly = true)
    public List<ClearingFileView> latest() {
        List<ClearingFile> latest = files.findByOrderByClearingDateDescAnnouncedAtDesc(Limit.of(15));
        Map<UUID, List<ReconciliationGap>> byFile = gaps
                .findByFileIdInOrderById(latest.stream().map(ClearingFile::getId).toList()).stream()
                .collect(Collectors.groupingBy(ReconciliationGap::getFileId));
        return latest.stream().map(f -> ClearingFileView.of(f, byFile.getOrDefault(f.getId(), List.of()))).toList();
    }
}
