package com.bankati.issuer.service;

import java.security.SecureRandom;

import org.springframework.stereotype.Component;

/** Numéros de compte : 24 chiffres, avec un code banque fictif (999). */
@Component
class AccountNumbers {

    private final SecureRandom random = new SecureRandom();

    String next() {
        StringBuilder number = new StringBuilder("999");
        while (number.length() < 24) {
            number.append(random.nextInt(10));
        }
        return number.toString();
    }
}
