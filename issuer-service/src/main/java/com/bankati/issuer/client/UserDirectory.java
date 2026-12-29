package com.bankati.issuer.client;

import java.time.Duration;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bankati.issuer.exception.BusinessException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Vérifie auprès de user-service qu'un client existe, avec le jeton de l'agent qui fait la demande.
 * Le compte ne peut donc pas être ouvert au nom d'un inconnu ou d'un agent.
 */
@Component
public class UserDirectory {

    private final RestClient userService;

    public UserDirectory(HttpClients httpClients, @Value("${bankati.user-service.url}") String url) {
        this.userService = httpClients.create(url, Duration.ofSeconds(1), Duration.ofSeconds(3));
    }

    public UserView requireClient(UUID userId, String agentToken) {
        UserView user;
        try {
            user = userService.get().uri("/api/users/{id}", userId)
                    .headers(h -> h.setBearerAuth(agentToken))
                    .retrieve()
                    .body(UserView.class);
        } catch (HttpClientErrorException.NotFound ex) {
            throw BusinessException.notFound("Client introuvable");
        } catch (HttpClientErrorException.Forbidden | HttpClientErrorException.Unauthorized ex) {
            throw BusinessException.forbidden("Opération refusée par le service utilisateurs");
        } catch (RestClientException ex) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE, "USER_SERVICE_UNAVAILABLE",
                    "Service utilisateurs indisponible, réessayer plus tard");
        }
        if (!"CLIENT".equals(user.role())) {
            throw BusinessException.badRequest("Un compte ne peut être ouvert que pour un CLIENT");
        }
        return user;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UserView(UUID id, String firstName, String lastName, String role) {
    }
}
