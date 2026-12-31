package com.bankati.issuer.clearing;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.client.ClearingFileAnnounce;

/** Fichiers de compensation. Transactions courtes, sans appel réseau. Le rapprochement arrive avec CFL-73. */
@Component
public class ClearingStore {

    private static final Logger log = LoggerFactory.getLogger(ClearingStore.class);
    private static final Limit BATCH = Limit.of(10);

    private final ClearingFileRepository files;

    public ClearingStore(ClearingFileRepository files) {
        this.files = files;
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

    @Transactional
    public void imported(UUID id, String content, ClearingContent parsed) {
        ClearingFile file = files.findByIdForUpdate(id).orElseThrow();
        file.imported(content, parsed.lines().size(), parsed.capturesTotal(), parsed.refundsTotal());
        log.info("Fichier de compensation importé id={} journée={} lignes={}", id, file.getClearingDate(),
                parsed.lines().size());
    }

    @Transactional(readOnly = true)
    public List<ClearingFileView> latest() {
        return files.findByOrderByClearingDateDescAnnouncedAtDesc(Limit.of(15)).stream()
                .map(ClearingFileView::of).toList();
    }
}
