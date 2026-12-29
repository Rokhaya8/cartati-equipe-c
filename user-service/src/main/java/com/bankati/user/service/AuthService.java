package com.bankati.user.service;

import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.user.domain.User;
import com.bankati.user.dto.ChangePasswordRequest;
import com.bankati.user.dto.LoginRequest;
import com.bankati.user.dto.LoginResponse;
import com.bankati.user.dto.TokenResponse;
import com.bankati.user.exception.AccountBlockedException;
import com.bankati.user.exception.InvalidCredentialsException;
import com.bankati.user.exception.InvalidPasswordChangeException;
import com.bankati.user.repository.UserRepository;
import com.bankati.user.security.TokenService;

/**
 * Vérification des identifiants, blocage après trop d'échecs et changement de mot de passe.
 */
@Service
@Transactional(readOnly = true)
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final int maxFailedAttempts;
    private final String unknownUserHash;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, TokenService tokenService,
                       @Value("${bankati.login.max-failed-attempts}") int maxFailedAttempts) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.maxFailedAttempts = maxFailedAttempts;
        this.unknownUserHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    /**
     * noRollbackFor est indispensable : la méthode lance une exception quand le mot de passe
     * est faux. Sans cette option, Spring annulerait la transaction, le compteur d'échecs
     * serait perdu et le compte ne se bloquerait jamais.
     */
    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    public LoginResponse login(LoginRequest request) {
        Optional<User> found = userRepository.findByPhoneNumberForUpdate(request.phoneNumber());
        if (found.isEmpty()) {
            // Même calcul que pour un numéro connu : la durée ne révèle pas quels numéros existent.
            passwordEncoder.matches(request.password(), unknownUserHash);
            throw new InvalidCredentialsException();
        }

        User user = found.get();
        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            user.recordFailedLogin(maxFailedAttempts);
            log.info("Échec de connexion id={} échecs={} bloqué={}",
                    user.getId(), user.getFailedLoginAttempts(), user.isBlocked());
            throw new InvalidCredentialsException();
        }
        if (user.isBlocked()) {
            throw new AccountBlockedException();
        }

        user.recordSuccessfulLogin();
        TokenResponse token = tokenService.issueForUser(user);
        log.info("Connexion réussie id={} role={}", user.getId(), user.getRole());
        return new LoginResponse(user.getId(), user.getRole(), user.isMustChangePassword(),
                token.accessToken(), token.tokenType(), token.expiresIn());
    }

    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = userRepository.findById(userId).orElseThrow(InvalidCredentialsException::new);
        if (user.isBlocked()) {
            throw new AccountBlockedException();
        }
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new InvalidCredentialsException();
        }
        if (request.currentPassword().equals(request.newPassword())) {
            throw new InvalidPasswordChangeException("Le nouveau mot de passe doit être différent de l'actuel");
        }

        user.changePassword(passwordEncoder.encode(request.newPassword()));
        log.info("Mot de passe changé id={}", userId);
    }
}
