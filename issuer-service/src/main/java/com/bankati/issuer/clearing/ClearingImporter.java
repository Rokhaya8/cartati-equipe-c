package com.bankati.issuer.clearing;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;

import com.bankati.issuer.client.ClearingFilesClient;
import com.bankati.issuer.config.CorrelationIdFilter;

/**
 * Télécharge et vérifie les fichiers annoncés. L'annonce est d'abord écrite en base :
 * si le switch ne répond pas, ou si la banque redémarre, l'import reprend tout seul.
 */
@Service
public class ClearingImporter {

    private static final Logger log = LoggerFactory.getLogger(ClearingImporter.class);

    private final ClearingStore store;
    private final ClearingFilesClient switchFiles;

    public ClearingImporter(ClearingStore store, ClearingFilesClient switchFiles) {
        this.store = store;
        this.switchFiles = switchFiles;
    }

    @Scheduled(fixedDelay = 1000)
    public void importDue() {
        for (UUID id : store.due()) {
            MDC.put(CorrelationIdFilter.MDC_KEY, UUID.randomUUID().toString());
            try {
                store.startImport(id).ifPresent(this::importFile);
            } catch (RuntimeException ex) {
                log.error("Import impossible du fichier {}, nouvel essai plus tard", id, ex);
            } finally {
                MDC.clear();
            }
        }
    }

    /** Filet de sécurité si une annonce RabbitMQ s'est perdue : on demande la liste au switch. */
    @Scheduled(initialDelay = 30_000, fixedDelay = 600_000)
    public void catchUp() {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        try {
            for (LocalDate date = today.minusDays(2); !date.isAfter(today); date = date.plusDays(1)) {
                switchFiles.findByDate(date).forEach(store::announce);
            }
        } catch (RestClientException ex) {
            log.info("Rattrapage des fichiers impossible, le switch ne répond pas");
        }
    }

    /** @return le nombre de fichiers à importer : jamais reçus, ou refusés et demandés à nouveau */
    public int search(LocalDate clearingDate) {
        return (int) switchFiles.findByDate(clearingDate).stream().filter(store::requestAgain).count();
    }

    private void importFile(ClearingFile file) {
        byte[] received;
        try {
            received = switchFiles.download(file.getId());
        } catch (RestClientException ex) {
            log.warn("Fichier {} non téléchargé, nouvel essai plus tard", file.getId());
            store.downloadFailed(file.getId());
            return;
        }
        try {
            // L'empreinte annoncée prouve que le fichier n'a pas été coupé ni modifié en route.
            if (received == null || !sha256(received).equals(file.getSha256())) {
                throw new InvalidClearingFileException("empreinte différente de celle annoncée");
            }
            String content = new String(received, StandardCharsets.UTF_8);
            store.imported(file.getId(), content,
                    ClearingContent.parse(content, file.getId(), file.getClearingDate()));
        } catch (InvalidClearingFileException ex) {
            store.rejected(file.getId(), ex.getMessage());
        }
    }

    private static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 indisponible", ex);
        }
    }
}
