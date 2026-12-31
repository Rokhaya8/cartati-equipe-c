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
import com.bankati.issuer.dto.internal.CaptureRequest;
import com.bankati.issuer.dto.internal.CaptureResponse;
import com.bankati.issuer.dto.internal.RefundRequest;
import com.bankati.issuer.dto.internal.RefundResponse;
import com.bankati.issuer.service.AuthenticationService;
import com.bankati.issuer.service.AuthorizationService;
import com.bankati.issuer.service.SettlementService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Appels du switch (contracts/issuer-api.yaml). SecurityConfig n'accepte que switch-service.
 * La route d'annulation (CFL-56) est ajoutée dans son ticket.
 */
@RestController
@RequestMapping("/internal")
@Tag(name = "Switch vers émetteur")
public class InternalController {

    private final AuthenticationService authenticationService;
    private final AuthorizationService authorizationService;
    private final SettlementService settlementService;

    public InternalController(AuthenticationService authenticationService, AuthorizationService authorizationService,
                              SettlementService settlementService) {
        this.authenticationService = authenticationService;
        this.authorizationService = authorizationService;
        this.settlementService = settlementService;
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

    @PostMapping("/captures")
    @Operation(summary = "Débiter le montant réservé. Peut être renvoyé sans danger")
    public CaptureResponse capture(@Valid @RequestBody CaptureRequest request) {
        return traced(request.transactionId(), () -> settlementService.capture(request));
    }

    @PostMapping("/refunds")
    @Operation(summary = "Rembourser tout ou partie d'un paiement débité. Peut être renvoyé sans danger")
    public RefundResponse refund(@Valid @RequestBody RefundRequest request) {
        return traced(request.transactionId(), () -> settlementService.refund(request));
    }

    /** Ajoute l'identifiant de transaction à toutes les lignes de log de la demande. */
    private static <T> T traced(UUID transactionId, Supplier<T> action) {
        MDC.put("transactionId", transactionId.toString());
        return action.get();
    }
}
