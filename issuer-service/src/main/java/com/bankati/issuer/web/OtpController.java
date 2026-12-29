package com.bankati.issuer.web;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.issuer.dto.OtpSubmission;
import com.bankati.issuer.dto.OtpView;
import com.bankati.issuer.service.AuthenticationService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Page de la banque où le client saisit son code. Elle est publique, comme la vraie page 3D Secure :
 * l'identifiant est impossible à deviner, il y a 3 essais, et le code n'arrive que sur le téléphone du client.
 */
@RestController
@RequestMapping("/api/issuer/otp")
@Tag(name = "Validation OTP")
@SecurityRequirements
public class OtpController {

    private final AuthenticationService authenticationService;

    public OtpController(AuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
    }

    @GetMapping("/{authenticationId}")
    @Operation(summary = "Paiement à valider")
    public OtpView view(@PathVariable UUID authenticationId) {
        return authenticationService.view(authenticationId);
    }

    @PostMapping("/{authenticationId}")
    @Operation(summary = "Envoyer le code reçu par SMS")
    public OtpView submit(@PathVariable UUID authenticationId, @Valid @RequestBody OtpSubmission submission) {
        return authenticationService.submitCode(authenticationId, submission.code());
    }
}
