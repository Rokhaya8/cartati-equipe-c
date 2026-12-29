package com.bankati.issuer.crypto;

import java.util.Base64;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Quatre clés séparées : si l'une fuit, les autres protections tiennent toujours.
 */
@ConfigurationProperties("bankati.keys")
public record KeyProperties(String cardEncryption, String cardFingerprint, String cardCvv, String otp) {

    public KeyProperties {
        check("CARD_ENCRYPTION_KEY", cardEncryption);
        check("CARD_FINGERPRINT_KEY", cardFingerprint);
        check("CARD_CVV_KEY", cardCvv);
        check("OTP_KEY", otp);
    }

    private static void check(String name, String value) {
        boolean valid;
        try {
            valid = value != null && Base64.getDecoder().decode(value).length == 32;
        } catch (IllegalArgumentException ex) {
            valid = false;
        }
        if (!valid) {
            throw new IllegalStateException(name + " doit contenir 32 octets en base64 (voir README)");
        }
    }

    @Override
    public String toString() {
        return "KeyProperties[masqué]";
    }
}
