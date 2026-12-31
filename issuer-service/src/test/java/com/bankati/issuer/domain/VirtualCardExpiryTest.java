package com.bankati.issuer.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/**
 * CFL-62 : une carte virtuelle est jugée au moment où la demande d'autorisation arrive.
 * Si elle expire pendant le traitement (attente du verrou sur le compte, par exemple), le paiement reste accepté.
 */
class VirtualCardExpiryTest {

    private static final Instant EXPIRES_AT = Instant.parse("2026-06-15T10:00:00Z");

    @Test
    void request_received_one_second_before_expiry_is_accepted() {
        Card card = virtualCard(EXPIRES_AT);

        assertThat(card.refusalReason(EXPIRES_AT.minusSeconds(1))).isEmpty();
    }

    @Test
    void card_expiring_during_processing_is_judged_on_arrival_time() {
        Card card = virtualCard(EXPIRES_AT);
        Instant receivedAt = EXPIRES_AT.minusMillis(200);
        Instant decidedAt = EXPIRES_AT.plusSeconds(2);

        // Le processeur garde l'heure d'arrivée : la décision tombe après l'expiration, mais compte l'arrivée.
        assertThat(card.refusalReason(receivedAt)).isEmpty();
        assertThat(card.refusalReason(decidedAt)).contains(RefusalCode.CARTE_EXPIREE);
    }

    @Test
    void request_received_exactly_at_expiry_is_refused() {
        Card card = virtualCard(EXPIRES_AT);

        assertThat(card.refusalReason(EXPIRES_AT)).contains(RefusalCode.CARTE_EXPIREE);
    }

    @Test
    void request_received_after_expiry_is_refused() {
        Card card = virtualCard(EXPIRES_AT);

        assertThat(card.refusalReason(EXPIRES_AT.plus(Duration.ofMinutes(5)))).contains(RefusalCode.CARTE_EXPIREE);
    }

    @Test
    void blocked_virtual_card_is_refused_as_blocked_even_before_expiry() {
        Card card = virtualCard(EXPIRES_AT);
        card.block();

        assertThat(card.refusalReason(EXPIRES_AT.minusSeconds(60))).contains(RefusalCode.CARTE_BLOQUEE);
    }

    @Test
    void classic_card_ignores_virtual_expiry_rules() {
        Card card = Card.issue(UUID.randomUUID(), CardType.CLASSIQUE, UUID.randomUUID(), "chiffre", "empreinte",
                "999901******0000", YearMonth.from(EXPIRES_AT.atOffset(ZoneOffset.UTC)), new BigDecimal("500.00"),
                new BigDecimal("2000.00"), UUID.randomUUID());

        assertThat(card.refusalReason(EXPIRES_AT.plus(Duration.ofHours(6)))).isEmpty();
    }

    private static Card virtualCard(Instant expiresAt) {
        BigDecimal max = new BigDecimal("300.00");
        Card card = Card.issue(UUID.randomUUID(), CardType.VIRTUELLE, UUID.randomUUID(), "chiffre", "empreinte",
                "999903******0000", YearMonth.from(expiresAt.atOffset(ZoneOffset.UTC)), max, max, UUID.randomUUID());
        card.restrict(max, expiresAt, false, false);
        return card;
    }
}
