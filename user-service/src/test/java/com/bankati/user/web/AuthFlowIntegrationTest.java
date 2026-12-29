package com.bankati.user.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.security.KeyPairGenerator;
import java.util.Base64;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

/**
 * Parcours complet dans le service :
 * connexion de l'administrateur initial, changement de mot de passe obligatoire,
 * création d'un agent, puis création d'un client par cet agent.
 */
@SpringBootTest(properties = "management.endpoints.web.exposure.include=health,prometheus")
@AutoConfigureMockMvc
@AutoConfigureObservability
@ActiveProfiles("test")
class AuthFlowIntegrationTest {

    private static final String AUTHORIZATION = "Authorization";
    private static final String ADMIN_PHONE = "0600000000";
    private static final String ADMIN_INITIAL_PASSWORD = "Admin-Initial-2026";
    private static final String ADMIN_NEW_PASSWORD = "Admin-Nouveau-2026";

    /** Clé générée à chaque exécution : aucune clé privée dans le dépôt, même de test. */
    @DynamicPropertySource
    static void jwtKey(DynamicPropertyRegistry registry) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String key = Base64.getEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
        registry.add("bankati.jwt.private-key", () -> key);
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void internal_prometheus_scrape_succeeds_without_a_user_session() throws Exception {
        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("jvm_memory_used_bytes")));
    }

    @Test
    void full_onboarding_flow() throws Exception {
        // 1. Première connexion : seul le changement de mot de passe est autorisé
        JsonNode firstLogin = login(ADMIN_PHONE, ADMIN_INITIAL_PASSWORD);
        assertThat(firstLogin.get("passwordChangeRequired").asBoolean()).isTrue();
        String adminToken = firstLogin.get("accessToken").asText();

        mvc.perform(get("/api/users/me").header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));

        // 2. Changement de mot de passe
        changePassword(adminToken, ADMIN_INITIAL_PASSWORD, ADMIN_NEW_PASSWORD);

        // 3. L'administrateur a maintenant accès à son profil
        JsonNode secondLogin = login(ADMIN_PHONE, ADMIN_NEW_PASSWORD);
        assertThat(secondLogin.get("passwordChangeRequired").asBoolean()).isFalse();
        adminToken = secondLogin.get("accessToken").asText();
        mvc.perform(get("/api/users/me").header(AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("ADMIN"));

        // 4. L'administrateur crée un agent
        JsonNode agent = createUser(adminToken, "0612345678", "AGENT", "AA111111");
        String agentPhone = agent.get("user").get("phoneNumber").asText();
        String agentTempPassword = agent.get("temporaryPassword").asText();

        // 5. L'agent se connecte, change son mot de passe, puis crée un client
        String agentToken = login(agentPhone, agentTempPassword).get("accessToken").asText();
        changePassword(agentToken, agentTempPassword, "Agent-Nouveau-2026");
        agentToken = login(agentPhone, "Agent-Nouveau-2026").get("accessToken").asText();

        createUser(agentToken, "0698765432", "CLIENT", "BB222222");

        // 6. Un agent ne peut pas lister tous les utilisateurs
        mvc.perform(get("/api/users").header(AUTHORIZATION, "Bearer " + agentToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_OPERATION"));
    }

    @Test
    void wrong_password_is_rejected_with_a_stable_error_code() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phoneNumber": "0600000000", "password": "mauvais"}
                                """))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void request_without_token_is_rejected() throws Exception {
        mvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    private JsonNode login(String phone, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phoneNumber": "%s", "password": "%s"}
                                """.formatted(phone, password)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private void changePassword(String token, String current, String next) throws Exception {
        mvc.perform(post("/api/auth/change-password")
                        .header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword": "%s", "newPassword": "%s"}
                                """.formatted(current, next)))
                .andExpect(status().isNoContent());
    }

    private JsonNode createUser(String token, String phone, String role, String nationalId) throws Exception {
        MvcResult result = mvc.perform(post("/api/users")
                        .header(AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"phoneNumber": "%s", "firstName": "Test", "lastName": "CardFlow",
                                 "nationalId": "%s", "role": "%s"}
                                """.formatted(phone, nationalId, role)))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }
}
