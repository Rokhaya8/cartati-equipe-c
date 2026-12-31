package com.bankati.issuer.web;

import java.util.UUID;
import java.util.function.Supplier;

import org.slf4j.MDC;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.issuer.dto.internal.AuthenticationRequest;
import com.bankati.issuer.dto.internal.AuthenticationResponse;
import com.bankati.issuer.dto.internal.AuthorizationRequest;
import com.bankati.issuer.dto.internal.AuthorizationResponse;
import com.bankati.issuer.dto.internal.CancellationRequest;
import com.bankati.issuer.dto.internal.CancellationResponse;
import com.bankati.issuer.service.AuthenticationService;
import com.bankati.issuer.service.AuthorizationService;
import com.bankati.issuer.service.CancellationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Appels du switch (contracts/issuer-api.yaml). SecurityConfig n'accepte que switch-service.
 * Les routes de capture et de remboursement (CFL-71) sont ajoutées dans leur ticket.
 */
@RestController
@RequestMapping("/internal")
@Tag(name = "Switch vers émetteur")
public class InternalController {

    private final AuthenticationService authenticationService;
    private final AuthorizationService authorizationService;
    private final CancellationService cancellationService;

    public InternalController(AuthenticationService authenticationService, AuthorizationService authorizationService,
                              CancellationService cancellationService) {
        this.authenticationService = authenticationService;
        this.authorizationService = authorizationService;
        this.cancellationService = cancellationService;
    }

    @PostMapping("/authentications")
    @Operation(summary = "Vérifier la carte et envoyer un code OTP")
    public AuthenticationResponse authenticate(@Valid @RequestBody AuthenticationRequest request) {
        return traced(request.transactionId(), () -> authenticationService.start(request));
    }

    @PostMapping("/authorizations")
    @Operation(summary = "Décider l'autorisation et réserver le montant")
    public AuthorizationResponse authorize(@Valid @RequestBody AuthorizationRequest request) {
        return traced(request.transactionId(), () -> authorizationService.decide(request));
    }

    @PostMapping("/cancellations")
    @Operation(summary = "Annuler (reversal) et libérer le montant réservé. Peut être renvoyé sans danger")
    public CancellationResponse cancel(@Valid @RequestBody CancellationRequest request) {
        return traced(request.transactionId(), () -> cancellationService.cancel(request));
    }

    /** Ajoute l'identifiant de transaction à toutes les lignes de log de la demande. */
    private static <T> T traced(UUID transactionId, Supplier<T> action) {
        MDC.put("transactionId", transactionId.toString());
        return action.get();
    }
}
