package com.bankati.user.security;

import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.user.domain.User;
import com.bankati.user.exception.AccountBlockedException;
import com.bankati.user.exception.PasswordChangeRequiredException;
import com.bankati.user.exception.UnauthenticatedException;
import com.bankati.user.repository.UserRepository;

/**
 * Identifie l'utilisateur à l'origine d'une requête, à partir du jeton JWT déjà vérifié
 * par Spring Security. L'en-tête X-User-Id du socle n'est plus lu.
 *
 * Le statut est relu en base : un compte bloqué perd l'accès tout de suite,
 * sans attendre l'expiration de son jeton.
 */
@Component
public class CurrentUserProvider {

    private final UserRepository userRepository;

    public CurrentUserProvider(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public AuthenticatedUser current() {
        User user = userRepository.findById(currentId()).orElseThrow(UnauthenticatedException::new);
        if (user.isBlocked()) {
            throw new AccountBlockedException();
        }
        if (user.isMustChangePassword()) {
            throw new PasswordChangeRequiredException();
        }
        return new AuthenticatedUser(user.getId(), user.getRole());
    }

    /** Identifiant seul, sans contrôle : utilisé par le changement de mot de passe. */
    public UUID currentId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token) {
            return UUID.fromString(token.getToken().getSubject());
        }
        throw new UnauthenticatedException();
    }
}
