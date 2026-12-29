package com.bankati.issuer.service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.bankati.issuer.crypto.CardCrypto;
import com.bankati.issuer.crypto.CardNumbers;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.CardType;

/** Fabrique une carte : numéro tiré au hasard puis chiffré. L'appelant l'enregistre, une fois complète. */
@Component
class CardFactory {

    private final CardCrypto crypto;

    CardFactory(CardCrypto crypto) {
        this.crypto = crypto;
    }

    Card create(CardType type, String bin, UUID accountId, YearMonth expiry, BigDecimal dailyLimit,
                BigDecimal monthlyLimit, UUID createdBy) {
        String pan = CardNumbers.generate(bin);
        UUID id = UUID.randomUUID();
        return Card.issue(id, type, accountId, crypto.encryptPan(pan, id), crypto.fingerprint(pan),
                CardNumbers.mask(pan), expiry, dailyLimit, monthlyLimit, createdBy);
    }
}
