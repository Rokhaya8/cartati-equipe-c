package com.bankati.issuer.web;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;

import com.bankati.issuer.clearing.ClearingFileView;
import com.bankati.issuer.clearing.ClearingImporter;
import com.bankati.issuer.clearing.ClearingStore;
import com.bankati.issuer.exception.BusinessException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/issuer/agent/clearing-files")
@PreAuthorize("hasRole('AGENT')")
@Tag(name = "Agent de la banque : rapprochement")
public class ClearingController {

    private final ClearingStore store;
    private final ClearingImporter importer;

    public ClearingController(ClearingStore store, ClearingImporter importer) {
        this.store = store;
        this.importer = importer;
    }

    @GetMapping
    @Operation(summary = "Derniers fichiers de compensation et leurs écarts")
    public List<ClearingFileView> latest() {
        return store.latest();
    }

    @PostMapping("/{fileId}/compare")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Refaire la comparaison d'un fichier déjà importé")
    public void compareAgain(@PathVariable UUID fileId) {
        store.compareAgain(fileId);
    }

    @PostMapping("/search")
    @Operation(summary = "Demander au switch les fichiers d'une journée, si l'annonce s'est perdue")
    public SearchResult search(@RequestParam LocalDate clearingDate) {
        try {
            return new SearchResult(importer.search(clearingDate));
        } catch (RestClientException ex) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "SWITCH_UNAVAILABLE",
                    "Le switch ne répond pas, réessayer plus tard");
        }
    }

    public record SearchResult(int newFiles) {
    }
}
