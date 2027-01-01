package com.bankati.issuer.client;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** Télécharge les fichiers de compensation chez le switch (contracts/clearing-api.yaml). */
@Component
public class ClearingFilesClient {

    private static final String AUDIENCE = "switch-service";

    private final RestClient switchService;
    private final ServiceTokenProvider tokens;

    public ClearingFilesClient(HttpClients httpClients, ServiceTokenProvider tokens,
                               @Value("${bankati.switch.url}") String url) {
        this.switchService = httpClients.create(url, Duration.ofSeconds(1), Duration.ofSeconds(10));
        this.tokens = tokens;
    }

    /** Les octets exacts, et pas du texte : l'empreinte se calcule sur ce qui a vraiment été reçu. */
    public byte[] download(UUID fileId) {
        return switchService.get().uri("/internal/clearing-files/{fileId}", fileId)
                .headers(h -> h.setBearerAuth(tokens.get(AUDIENCE)))
                .retrieve()
                .body(byte[].class);
    }

    public List<ClearingFileAnnounce> findByDate(LocalDate clearingDate) {
        return switchService.get().uri("/internal/clearing-files?clearingDate={date}", clearingDate)
                .headers(h -> h.setBearerAuth(tokens.get(AUDIENCE)))
                .retrieve()
                .body(new ParameterizedTypeReference<>() {
                });
    }
}
