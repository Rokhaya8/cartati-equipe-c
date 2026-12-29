package com.bankati.user.security;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Tout est fermé par défaut : seuls les chemins listés ici sont publics.
 *
 * La protection CSRF est désactivée car le jeton voyage dans l'en-tête Authorization,
 * que le navigateur n'envoie jamais tout seul (contrairement à un cookie).
 */
@Configuration
public class SecurityConfig {

    private static final String FRONT = "AUD_" + TokenService.FRONT_AUDIENCE;
    private static final String PASSWORD_CHANGE = "AUD_" + TokenService.PASSWORD_CHANGE_AUDIENCE;

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ProblemSecurityHandler problems) throws Exception {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(SecurityConfig::authorities);

        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/service-token").permitAll()
                        .requestMatchers("/.well-known/jwks.json", "/actuator/health/**", "/actuator/prometheus", "/error").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/change-password").hasAnyAuthority(FRONT, PASSWORD_CHANGE)
                        .anyRequest().hasAuthority(FRONT))
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.jwtAuthenticationConverter(converter))
                        .authenticationEntryPoint(problems)
                        .accessDeniedHandler(problems))
                .exceptionHandling(e -> e.authenticationEntryPoint(problems).accessDeniedHandler(problems))
                .build();
    }

    private static List<GrantedAuthority> authorities(Jwt jwt) {
        return jwt.getAudience().stream()
                .<GrantedAuthority>map(audience -> new SimpleGrantedAuthority("AUD_" + audience))
                .toList();
    }
}
