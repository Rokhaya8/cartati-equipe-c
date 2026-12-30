package com.bankati.user.web;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.bankati.user.domain.Role;
import com.bankati.user.domain.User;
import com.bankati.user.repository.UserRepository;
import com.bankati.user.security.JwtConfig;
import com.bankati.user.security.TokenService;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;

/**
 * CFL-81 : validation du JWT par user-service. Seul un jeton signé par user-service, non expiré,
 * émis par lui et destiné aux écrans ouvre l'accès ; le rôle vient toujours de la base.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class JwtValidationIntegrationTest {

    private static final String AUTHORIZATION = "Authorization";

    /** Clé générée à chaque exécution : aucune clé privée dans le dépôt, même de test. */
    @DynamicPropertySource
    static void jwtKey(DynamicPropertyRegistry registry) throws Exception {
        String key = Base64.getEncoder().encodeToString(rsaKeyPair().getPrivate().getEncoded());
        registry.add("bankati.jwt.private-key", () -> key);
    }

    @Autowired
    private MockMvc mvc;
    @Autowired
    private UserRepository users;
    @Autowired
    private TokenService tokens;
    @Autowired
    private JwtEncoder encoder;

    private User client;

    @BeforeEach
    void createClient() {
        client = newUser(Role.CLIENT);
    }

    @Test
    void valid_token_gives_access() throws Exception {
        String token = tokens.issueForUser(client).accessToken();

        withToken(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("CLIENT"));
    }

    @Test
    void missing_token_is_rejected() throws Exception {
        mvc.perform(get("/api/users/me")).andExpect(unauthenticated(401));
    }

    @Test
    void expired_token_is_rejected() throws Exception {
        Instant issued = Instant.now().minus(2, ChronoUnit.HOURS);
        String token = sign(encoder, claims(client, TokenService.FRONT_AUDIENCE, JwtConfig.ISSUER)
                .issuedAt(issued)
                .expiresAt(issued.plus(30, ChronoUnit.MINUTES))
                .build());

        withToken(token).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void token_signed_with_another_key_is_rejected() throws Exception {
        String token = sign(foreignEncoder(), claims(client, TokenService.FRONT_AUDIENCE, JwtConfig.ISSUER).build());

        withToken(token).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void token_whose_content_was_modified_is_rejected() throws Exception {
        String[] parts = tokens.issueForUser(client).accessToken().split("\\.");
        String payload = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8)
                .replace("\"CLIENT\"", "\"ADMIN\"");
        String tampered = parts[0] + "." + base64Url(payload) + "." + parts[2];

        withToken(tampered).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void unsigned_token_is_rejected() throws Exception {
        String header = base64Url("{\"alg\":\"none\",\"typ\":\"JWT\"}");
        String payload = base64Url("""
                {"iss":"%s","sub":"%s","aud":["%s"],"role":"ADMIN","exp":%d}
                """.formatted(JwtConfig.ISSUER, client.getId(), TokenService.FRONT_AUDIENCE,
                Instant.now().plus(1, ChronoUnit.HOURS).getEpochSecond()).strip());

        withToken(header + "." + payload + ".").andExpect(status().isUnauthorized());
    }

    @Test
    void token_from_another_issuer_is_rejected() throws Exception {
        String token = sign(encoder, claims(client, TokenService.FRONT_AUDIENCE, "autre-emetteur").build());

        withToken(token).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void service_token_cannot_call_screen_apis() throws Exception {
        String token = sign(encoder, claims(client, "issuer-service", JwtConfig.ISSUER).build());

        withToken(token).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN_OPERATION"));
    }

    @Test
    void insufficient_role_is_refused() throws Exception {
        String token = tokens.issueForUser(client).accessToken();

        mvc.perform(get("/api/users").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_OPERATION"));
    }

    @Test
    void role_written_in_the_token_does_not_grant_rights() throws Exception {
        // Même signé correctement, un rôle ADMIN dans le jeton ne compte pas : le rôle est relu en base.
        String token = sign(encoder, claims(client, TokenService.FRONT_AUDIENCE, JwtConfig.ISSUER)
                .claim("role", "ADMIN").build());

        mvc.perform(get("/api/users").header(AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN_OPERATION"));
    }

    @Test
    void blocked_account_loses_access_before_its_token_expires() throws Exception {
        String token = tokens.issueForUser(client).accessToken();
        client.block();
        users.save(client);

        withToken(token).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_BLOCKED"));
    }

    private ResultActions withToken(String token) throws Exception {
        return mvc.perform(get("/api/users/me").header(AUTHORIZATION, "Bearer " + token));
    }

    private static org.springframework.test.web.servlet.ResultMatcher unauthenticated(int status) {
        return result -> {
            status().is(status).match(result);
            jsonPath("$.code").value("UNAUTHENTICATED").match(result);
        };
    }

    private User newUser(Role role) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        String phone = "06" + String.format("%08d", random.nextInt(100_000_000));
        String nationalId = "JW" + random.nextInt(1_000_000, 10_000_000);
        User user = User.create(phone, "Test", "Jwt", null, nationalId, role, "non-utilise", null);
        user.changePassword("non-utilise");
        return users.save(user);
    }

    private static JwtClaimsSet.Builder claims(User user, String audience, String issuer) {
        Instant now = Instant.now();
        return JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .subject(user.getId().toString())
                .audience(List.of(audience))
                .issuedAt(now)
                .expiresAt(now.plus(15, ChronoUnit.MINUTES))
                .claim("role", user.getRole().name());
    }

    private static String sign(JwtEncoder encoder, JwtClaimsSet claims) {
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private static JwtEncoder foreignEncoder() throws Exception {
        var pair = rsaKeyPair();
        RSAKey key = new RSAKey.Builder((RSAPublicKey) pair.getPublic())
                .privateKey((RSAPrivateKey) pair.getPrivate())
                .keyIDFromThumbprint()
                .build();
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
    }

    private static java.security.KeyPair rsaKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static String base64Url(String text) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }
}
