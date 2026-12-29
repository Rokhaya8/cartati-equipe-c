package com.bankati.issuer.crypto;

import java.security.SecureRandom;

/**
 * Numéros de carte : 6 chiffres de BIN, 9 chiffres au hasard, 1 clé de Luhn.
 */
public final class CardNumbers {

    private static final SecureRandom RANDOM = new SecureRandom();

    private CardNumbers() {
    }

    public static String generate(String bin) {
        String partial = bin + "%09d".formatted(RANDOM.nextInt(1_000_000_000));
        return partial + luhnKey(partial);
    }

    public static boolean isValid(String pan) {
        int last = pan.length() - 1;
        return luhnKey(pan.substring(0, last)) == pan.charAt(last) - '0';
    }

    public static String mask(String pan) {
        return pan.substring(0, 6) + "******" + pan.substring(12);
    }

    /**
     * Luhn : en partant de la droite, on double un chiffre sur deux (moins 9 si le résultat dépasse 9).
     * La clé complète la somme jusqu'au multiple de 10 suivant. Elle détecte les fautes de frappe,
     * elle ne protège pas contre un fraudeur.
     */
    private static int luhnKey(String digits) {
        int sum = 0;
        boolean twice = true;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int digit = digits.charAt(i) - '0';
            if (twice) {
                digit *= 2;
                if (digit > 9) {
                    digit -= 9;
                }
            }
            sum += digit;
            twice = !twice;
        }
        return (10 - sum % 10) % 10;
    }
}
