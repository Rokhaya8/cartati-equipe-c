package com.bankati.issuer.crypto;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.YearMonth;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

/**
 * Toute la cryptographie des cartes, au même endroit.
 * <ul>
 *   <li>Numéro : chiffré en AES-GCM, donc relisible seulement avec la clé.</li>
 *   <li>Empreinte (HMAC) : permet de retrouver une carte par son numéro sans le déchiffrer.
 *       Un simple SHA-256 ne suffirait pas : il n'y a qu'un milliard de numéros par BIN,
 *       tous calculables en quelques minutes.</li>
 *   <li>CVV : recalculé à chaque fois, jamais stocké.</li>
 *   <li>OTP : seule son empreinte est stockée.</li>
 * </ul>
 */
@Component
public class CardCrypto {

    private static final int IV_LENGTH = 12;
    private static final int TAG_BITS = 128;

    private final SecureRandom random = new SecureRandom();
    private final SecretKeySpec encryptionKey;
    private final SecretKeySpec fingerprintKey;
    private final SecretKeySpec cvvKey;
    private final SecretKeySpec otpKey;

    public CardCrypto(KeyProperties keys) {
        this.encryptionKey = new SecretKeySpec(Base64.getDecoder().decode(keys.cardEncryption()), "AES");
        this.fingerprintKey = hmacKey(keys.cardFingerprint());
        this.cvvKey = hmacKey(keys.cardCvv());
        this.otpKey = hmacKey(keys.otp());
    }

    /** L'identifiant de la carte est lié au chiffré : on ne peut pas déplacer un numéro d'une ligne à l'autre. */
    public String encryptPan(String pan, UUID cardId) {
        byte[] iv = new byte[IV_LENGTH];
        random.nextBytes(iv);
        byte[] encrypted = aes(Cipher.ENCRYPT_MODE, iv, pan.getBytes(StandardCharsets.UTF_8), cardId);
        return Base64.getEncoder().encodeToString(
                ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array());
    }

    public String decryptPan(String stored, UUID cardId) {
        ByteBuffer buffer = ByteBuffer.wrap(Base64.getDecoder().decode(stored));
        byte[] iv = new byte[IV_LENGTH];
        buffer.get(iv);
        byte[] encrypted = new byte[buffer.remaining()];
        buffer.get(encrypted);
        return new String(aes(Cipher.DECRYPT_MODE, iv, encrypted, cardId), StandardCharsets.UTF_8);
    }

    public String fingerprint(String pan) {
        return hex(hmac(fingerprintKey, "pan:" + pan));
    }

    /** Empreinte du contenu d'une demande, pour reconnaître un doublon identique d'un doublon modifié. */
    public String requestHash(String content) {
        return hex(hmac(fingerprintKey, "demande:" + content));
    }

    public String cvv(String pan, YearMonth expiry) {
        int value = ByteBuffer.wrap(hmac(cvvKey, pan + "|" + expiry)).getInt() & Integer.MAX_VALUE;
        return "%03d".formatted(value % 1000);
    }

    public String otpHash(UUID authenticationId, String code) {
        return hex(hmac(otpKey, authenticationId + "|" + code));
    }

    public String newOtp() {
        return "%06d".formatted(random.nextInt(1_000_000));
    }

    /** Comparaison à durée constante. */
    public static boolean same(String expected, String received) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), received.getBytes(StandardCharsets.UTF_8));
    }

    private byte[] aes(int mode, byte[] iv, byte[] input, UUID cardId) {
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(mode, encryptionKey, new GCMParameterSpec(TAG_BITS, iv));
            cipher.updateAAD(cardId.toString().getBytes(StandardCharsets.UTF_8));
            return cipher.doFinal(input);
        } catch (GeneralSecurityException ex) {
            // Le message d'origine n'est pas repris : il ne doit rien révéler du contenu.
            throw new IllegalStateException("Chiffrement ou déchiffrement impossible pour la carte " + cardId);
        }
    }

    private static byte[] hmac(SecretKeySpec key, String content) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return mac.doFinal(content.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC indisponible", ex);
        }
    }

    private static SecretKeySpec hmacKey(String base64) {
        return new SecretKeySpec(Base64.getDecoder().decode(base64), "HmacSHA256");
    }

    private static String hex(byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }
}
