package com.bankati.issuer.contract;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.yaml.snakeyaml.Yaml;

import com.bankati.issuer.crypto.CardNumbers;
import com.bankati.issuer.domain.RefusalCode;
import com.bankati.issuer.domain.TransactionStatus;
import com.bankati.issuer.dto.internal.AuthorizationResponse;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.json.JsonMapper;

/**
 * CFL-31 : la réponse d'autorisation envoyée au switch respecte contracts/common.yaml.
 * Le contrat est relu à chaque exécution : si le code ou le contrat change sans l'autre, le pipeline échoue.
 */
class AuthorizationResponseContractTest {

    private static Map<String, Object> schemas;

    /** Même réglage JSON que application.yml : champs null absents, dates en texte ISO 8601. */
    private final ObjectMapper json = JsonMapper.builder()
            .findAndAddModules()
            .serializationInclusion(JsonInclude.Include.NON_NULL)
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

    @BeforeAll
    @SuppressWarnings("unchecked")
    static void readContract() throws IOException {
        Map<String, Object> document = new Yaml().load(Files.readString(Path.of("..", "contracts", "common.yaml")));
        schemas = (Map<String, Object>) ((Map<String, Object>) document.get("components")).get("schemas");
    }

    @Test
    void refusal_codes_are_the_same_in_java_and_in_the_contract() {
        List<String> java = Arrays.stream(RefusalCode.values()).map(Enum::name).toList();

        assertThat(java).containsExactlyInAnyOrderElementsOf(enumOf(schema("RefusalCode")));
    }

    @Test
    void authorized_response_respects_the_contract() {
        JsonNode body = json.valueToTree(new AuthorizationResponse(UUID.randomUUID(), TransactionStatus.AUTORISEE,
                null, "A1B2C3", maskedPan(), Instant.parse("2026-12-29T21:00:00Z")));

        assertRespectsResponseSchema(body);
        assertThat(body.get("authorizationCode").asText()).matches(pattern(property("authorizationCode")));
        assertThat(body.has("refusalCode")).as("refusalCode absent quand AUTORISEE").isFalse();
    }

    @ParameterizedTest
    @EnumSource(RefusalCode.class)
    void refused_response_respects_the_contract(RefusalCode code) {
        JsonNode body = json.valueToTree(new AuthorizationResponse(UUID.randomUUID(), TransactionStatus.REFUSEE,
                code, null, maskedPan(), Instant.parse("2026-12-29T21:00:00Z")));

        assertRespectsResponseSchema(body);
        assertThat(enumOf(schema("RefusalCode"))).contains(body.get("refusalCode").asText());
        assertThat(body.has("authorizationCode")).as("authorizationCode absent quand REFUSEE").isFalse();
    }

    private void assertRespectsResponseSchema(JsonNode body) {
        for (Object field : (List<?>) schema("AuthorizationResponse").get("required")) {
            assertThat(body.has((String) field)).as("champ obligatoire " + field).isTrue();
        }
        assertThat(enumOf(property("status"))).contains(body.get("status").asText());
        assertThat(UUID.fromString(body.get("transactionId").asText())).isNotNull();
        assertThat(body.get("maskedPan").asText()).matches(pattern(schema("MaskedPan")));
        assertThat(body.get("decidedAt").asText()).as("date ISO 8601 en UTC, suffixe Z").endsWith("Z");
        assertThat(Instant.parse(body.get("decidedAt").asText())).isNotNull();
    }

    private static String maskedPan() {
        return CardNumbers.mask(CardNumbers.generate("999901"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> schema(String name) {
        return (Map<String, Object>) schemas.get(name);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> property(String name) {
        return (Map<String, Object>) ((Map<String, Object>) schema("AuthorizationResponse").get("properties")).get(name);
    }

    @SuppressWarnings("unchecked")
    private static List<String> enumOf(Map<String, Object> schema) {
        return (List<String>) schema.get("enum");
    }

    private static String pattern(Map<String, Object> schema) {
        return (String) schema.get("pattern");
    }
}
