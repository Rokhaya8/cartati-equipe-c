package com.bankati.issuer.crypto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.security.SecureRandom;
import java.time.YearMonth;
import java.util.Base64;
import java.util.UUID;

import org.junit.jupiter.api.Test;

/** CFL-25 : le numéro est chiffré, le CVV recalculé, et une clé invalide empêche le démarrage. */
class CardCryptoTest {

    private static final String PAN = "9999013115803634";

    private final CardCrypto crypto = new CardCrypto(new KeyProperties(key(), key(), key(), key()));

    @Test
    void encrypted_pan_is_readable_only_with_the_same_card_id() {
        UUID cardId = UUID.randomUUID();

        String stored = crypto.encryptPan(PAN, cardId);

        assertThat(stored).doesNotContain(PAN);
        assertThat(crypto.decryptPan(stored, cardId)).isEqualTo(PAN);
        assertThatThrownBy(() -> crypto.decryptPan(stored, UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void cvv_has_three_digits_and_is_always_the_same_for_a_card() {
        YearMonth expiry = YearMonth.of(2029, 12);

        String cvv = crypto.cvv(PAN, expiry);

        assertThat(cvv).hasSize(3).containsOnlyDigits();
        assertThat(crypto.cvv(PAN, expiry)).isEqualTo(cvv);
    }

    @Test
    void fingerprint_finds_a_card_without_decrypting_it() {
        assertThat(crypto.fingerprint(PAN)).isEqualTo(crypto.fingerprint(PAN));
        assertThat(crypto.fingerprint(PAN)).doesNotContain(PAN);
    }

    @Test
    void a_key_that_is_not_32_bytes_is_refused() {
        assertThatThrownBy(() -> new KeyProperties("trop-courte", key(), key(), key()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CARD_ENCRYPTION_KEY");
    }

    private static String key() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
