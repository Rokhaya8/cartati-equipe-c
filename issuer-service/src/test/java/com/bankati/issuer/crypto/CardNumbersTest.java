package com.bankati.issuer.crypto;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

/** CFL-25 : un numéro de carte émis est toujours valide selon Luhn et masqué partout. */
class CardNumbersTest {

    private static final String BIN = "999901";

    @RepeatedTest(20)
    void generated_number_starts_with_the_bin_and_passes_luhn() {
        String pan = CardNumbers.generate(BIN);

        assertThat(pan).hasSize(16).containsOnlyDigits().startsWith(BIN);
        assertThat(CardNumbers.isValid(pan)).isTrue();
    }

    @Test
    void luhn_accepts_a_known_valid_number() {
        assertThat(CardNumbers.isValid("4111111111111111")).isTrue();
    }

    @Test
    void luhn_rejects_a_single_wrong_digit() {
        assertThat(CardNumbers.isValid("4111111111111112")).isFalse();
    }

    @Test
    void mask_keeps_only_the_bin_and_the_last_four_digits() {
        assertThat(CardNumbers.mask("9999011234567890")).isEqualTo("999901******7890");
    }
}
