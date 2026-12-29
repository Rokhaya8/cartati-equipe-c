package com.bankati.issuer.security;

import java.util.List;
import java.util.function.Function;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Ce service vérifie lui-même chaque jeton : on peut l'appeler sans passer par la gateway.
 * La vérification utilise la clé publique de user-service. Tout est fermé par défaut.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private static final String ISSUER = "cartati-user-service";

    /** Appels entre services : le jeton doit être destiné à ce service ET venir du bon appelant. */
    @Bean
    @Order(1)
    SecurityFilterChain internalApi(HttpSecurity http, ProblemSecurityHandler problems,
                                    @Value("${bankati.jwt.jwks-uri}") String jwksUri) throws Exception {
        return common(http.securityMatcher("/internal/**"), problems, decoder(jwksUri, "issuer-service"),
                jwt -> "SERVICE_" + jwt.getSubject())
                .authorizeHttpRequests(a -> a.anyRequest().hasAuthority("SERVICE_switch-service"))
                .build();
    }

    /** Appels des écrans : jeton d'un utilisateur. Les rôles sont contrôlés par @PreAuthorize. */
    @Bean
    @Order(2)
    SecurityFilterChain frontApi(HttpSecurity http, ProblemSecurityHandler problems,
                                 @Value("${bankati.jwt.jwks-uri}") String jwksUri) throws Exception {
        return common(http, problems, decoder(jwksUri, "cartati-front"), jwt -> "ROLE_" + jwt.getClaimAsString("role"))
                .authorizeHttpRequests(a -> a
                        .requestMatchers("/actuator/health/**", "/actuator/prometheus", "/error", "/api/issuer/otp/**").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .anyRequest().authenticated())
                .build();
    }

    private static HttpSecurity common(HttpSecurity http, ProblemSecurityHandler problems, JwtDecoder decoder,
                                       Function<Jwt, String> authority) throws Exception {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(jwt -> List.of(new SimpleGrantedAuthority(authority.apply(jwt))));
        return http
                // Pas de cookie, donc pas de risque CSRF : le jeton est dans l'en-tête Authorization.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.decoder(decoder).jwtAuthenticationConverter(converter))
                        .authenticationEntryPoint(problems)
                        .accessDeniedHandler(problems))
                .exceptionHandling(e -> e.authenticationEntryPoint(problems).accessDeniedHandler(problems));
    }

    /** Vérifie la signature, l'expiration, l'émetteur du jeton et son destinataire (aud). */
    private static JwtDecoder decoder(String jwksUri, String audience) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwksUri).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(ISSUER),
                new JwtClaimValidator<List<String>>("aud", aud -> aud != null && aud.contains(audience))));
        return decoder;
    }
}
