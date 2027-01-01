package com.bankati.issuer.clearing;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import com.bankati.issuer.client.ClearingFileAnnounce;

/**
 * Reçoit l'annonce « le fichier du jour est prêt ». Elle est seulement notée en base :
 * le message est donc confirmé très vite, et l'import a ses propres renvois.
 */
@Component
public class ClearingFileListener {

    private static final Logger log = LoggerFactory.getLogger(ClearingFileListener.class);

    private final ClearingStore store;

    public ClearingFileListener(ClearingStore store) {
        this.store = store;
    }

    @RabbitListener(queues = MessagingConfig.QUEUE)
    public void onFileReady(ClearingFileAnnounce announce) {
        try {
            if (!store.announce(announce)) {
                log.info("Annonce déjà reçue, ignorée : fichier {}", announce.fileId());
            }
        } catch (DataIntegrityViolationException ex) {
            log.info("Annonce reçue deux fois au même instant, ignorée : fichier {}", announce.fileId());
        }
    }
}
