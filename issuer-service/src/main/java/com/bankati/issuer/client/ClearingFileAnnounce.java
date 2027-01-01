package com.bankati.issuer.client;

import java.time.LocalDate;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Même contenu dans l'événement RabbitMQ et dans la liste des fichiers d'une journée. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record ClearingFileAnnounce(UUID fileId, LocalDate clearingDate, int lineCount, String sha256) {
}
