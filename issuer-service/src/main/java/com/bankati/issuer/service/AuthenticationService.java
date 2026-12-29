package com.bankati.issuer.service;

import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import com.bankati.issuer.dto.OtpView;
import com.bankati.issuer.dto.internal.AuthenticationRequest;
import com.bankati.issuer.dto.internal.AuthenticationResponse;
import com.bankati.issuer.phone.SimulatedPhone;

/**
 * Étape OTP. Le SMS part seulement après l'enregistrement en base :
 * si l'enregistrement échoue, aucun code inutile n'est envoyé.
 */
@Service
public class AuthenticationService {

    private final AuthenticationProcessor processor;
    private final SimulatedPhone phone;

    public AuthenticationService(AuthenticationProcessor processor, SimulatedPhone phone) {
        this.processor = processor;
        this.phone = phone;
    }

    public AuthenticationResponse start(AuthenticationRequest request) {
        AuthenticationProcessor.Started started;
        try {
            started = processor.start(request);
        } catch (DataIntegrityViolationException ex) {
            // La contrainte UNIQUE a bloqué un doublon arrivé au même instant.
            started = processor.replay(request);
        }
        if (started.sms() != null) {
            phone.send(started.ownerId(), started.sms());
        }
        return started.response();
    }

    public OtpView view(UUID authenticationId) {
        return processor.view(authenticationId);
    }

    public OtpView submitCode(UUID authenticationId, String code) {
        return processor.submitCode(authenticationId, code);
    }
}
