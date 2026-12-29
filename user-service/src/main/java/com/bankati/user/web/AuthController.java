package com.bankati.user.web;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.user.dto.ChangePasswordRequest;
import com.bankati.user.dto.LoginRequest;
import com.bankati.user.dto.LoginResponse;
import com.bankati.user.dto.ServiceTokenRequest;
import com.bankati.user.dto.TokenResponse;
import com.bankati.user.security.CurrentUserProvider;
import com.bankati.user.security.TokenService;
import com.bankati.user.service.AuthService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
@Tag(name = "Authentification")
public class AuthController {

    private final AuthService authService;
    private final TokenService tokenService;
    private final CurrentUserProvider currentUserProvider;

    public AuthController(AuthService authService, TokenService tokenService, CurrentUserProvider currentUserProvider) {
        this.authService = authService;
        this.tokenService = tokenService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Se connecter et recevoir un jeton (compte bloqué après 5 échecs)")
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    /**
     * Seul endpoint accessible avec un mot de passe provisoire (voir SecurityConfig).
     * L'utilisateur vient du jeton, et le mot de passe actuel est revérifié.
     */
    @PostMapping("/change-password")
    @Operation(summary = "Changer son mot de passe (obligatoire à la première connexion), puis se reconnecter")
    public ResponseEntity<Void> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        authService.changePassword(currentUserProvider.currentId(), request);
        return ResponseEntity.noContent().build();
    }

    /** Appelé directement par les services. La gateway ne route pas ce chemin. */
    @PostMapping("/service-token")
    @SecurityRequirements
    @Operation(summary = "Obtenir un jeton de service (5 minutes, une seule audience)")
    public TokenResponse serviceToken(@Valid @RequestBody ServiceTokenRequest request) {
        return tokenService.issueForService(request);
    }
}
