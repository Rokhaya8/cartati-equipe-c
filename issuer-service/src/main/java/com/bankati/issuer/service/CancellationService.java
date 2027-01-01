package com.bankati.issuer.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.bankati.issuer.dto.internal.CancellationRequest;
import com.bankati.issuer.dto.internal.CancellationResponse;

@Service
public class CancellationService {

    private final CancellationProcessor processor;

    public CancellationService(CancellationProcessor processor) {
        this.processor = processor;
    }

    public CancellationResponse cancel(CancellationRequest request) {
        try {
            return processor.cancel(request);
        } catch (DataIntegrityViolationException ex) {
            // La demande a été enregistrée au même instant. Elle existe maintenant : on l'annule normalement.
            return processor.cancel(request);
        }
    }
}
