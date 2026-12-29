package com.bankati.issuer.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.bankati.issuer.domain.Channel;
import com.bankati.issuer.dto.internal.AuthenticatedPayment;
import com.bankati.issuer.dto.internal.AuthorizationRequest;
import com.bankati.issuer.dto.internal.AuthorizationResponse;
import com.bankati.issuer.exception.BusinessException;

@Service
public class AuthorizationService {

    private final AuthorizationProcessor processor;

    public AuthorizationService(AuthorizationProcessor processor) {
        this.processor = processor;
    }

    public AuthorizationResponse decide(AuthorizationRequest request) {
        // Sans ce contrôle, un paiement en ligne pourrait éviter l'OTP en envoyant directement la carte.
        boolean withOtp = request.payment() instanceof AuthenticatedPayment;
        if (withOtp != (request.channel() == Channel.EN_LIGNE)) {
            throw BusinessException.badRequest(
                    "EN_LIGNE exige AUTHENTIFICATION, TERMINAL exige CARTE ou PORTEFEUILLE");
        }
        try {
            return processor.decide(request);
        } catch (DataIntegrityViolationException ex) {
            // La contrainte UNIQUE a bloqué un doublon arrivé au même instant : une seule réservation.
            return processor.replay(request);
        }
    }
}
