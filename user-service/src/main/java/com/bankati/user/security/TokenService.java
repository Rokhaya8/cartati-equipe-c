package com.bankati.user.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.bankati.user.domain.User;
import com.bankati.user.dto.ServiceTokenRequest;
import com.bankati.user.dto.TokenResponse;
import com.bankati.user.exception.ForbiddenOperationException;
import com.bankati.user.exception.InvalidCredentialsException;

/**
 * Fabrique les jetons signés.
 *
 * L'audience (aud) dit à qui le jeton est destiné. Un jeton d'utilisateur ne permet donc
 * pas d'appeler /internal/**, et un jeton destiné au switch est refusé par l'émetteur.
 */
@Service
public class TokenService {

    /** Jeton normal d'un utilisateur, accepté par toutes les API destinées aux écrans. */
    public static final String FRONT_AUDIENCE = "cartati-front";
    /** Jeton limité : mot de passe provisoire, seul le changement de mot de passe est permis. */
    public static final String PASSWORD_CHANGE_AUDIENCE = "cartati-password-change";

    private static final Logger log = LoggerFactory.getLogger(TokenService.class);

    private final JwtEncoder encoder;
    private final JwtProperties properties;
    private final ServiceClientsProperties clients;

    public TokenService(JwtEncoder encoder, JwtProperties properties, ServiceClientsProperties clients) {
        this.encoder = encoder;
        this.properties = properties;
        this.clients = clients;
    }

    public TokenResponse issueForUser(User user) {
        String audience = user.isMustChangePassword() ? PASSWORD_CHANGE_AUDIENCE : FRONT_AUDIENCE;
        return issue(user.getId().toString(), audience, properties.userTokenTtl(), user.getRole().name());
    }

    public TokenResponse issueForService(ServiceTokenRequest request) {
        ServiceClientsProperties.Client client = clients.serviceClients().get(request.clientId());
        if (client == null || !sameSecret(client.secret(), request.clientSecret())) {
            throw new InvalidCredentialsException();
        }
        if (!client.audiences().contains(request.audience())) {
            throw new ForbiddenOperationException(
                    request.clientId() + " n'a pas le droit d'appeler " + request.audience());
        }
        log.info("Jeton de service émis pour {} vers {}", request.clientId(), request.audience());
        return issue(request.clientId(), request.audience(), properties.serviceTokenTtl(), null);
    }

    private TokenResponse issue(String subject, String audience, Duration ttl, String role) {
        Instant now = Instant.now();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .issuer(JwtConfig.ISSUER)
                .subject(subject)
                .audience(List.of(audience))
                .issuedAt(now)
                .expiresAt(now.plus(ttl));
        if (role != null) {
            claims.claim("role", role);
        }
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
        return new TokenResponse(token, "Bearer", ttl.toSeconds());
    }

    /** Comparaison à durée constante : le temps de réponse ne révèle pas le début du secret. */
    private static boolean sameSecret(String expected, String received) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                received.getBytes(StandardCharsets.UTF_8));
    }
}
