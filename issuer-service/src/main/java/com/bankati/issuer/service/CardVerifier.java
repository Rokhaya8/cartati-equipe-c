package com.bankati.issuer.service;

import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.bankati.issuer.crypto.CardCrypto;
import com.bankati.issuer.crypto.CardNumbers;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.RefusalCode;
import com.bankati.issuer.dto.internal.CardPayment;
import com.bankati.issuer.dto.internal.ResolvedWalletPayment;
import com.bankati.issuer.repository.CardRepository;
import com.bankati.issuer.wallet.WalletStore;

/**
 * Contrôle une carte saisie : numéro, expiration, CVV, puis état de la carte.
 */
@Component
public class CardVerifier {

    private final CardRepository cards;
    private final CardCrypto crypto;
    private final WalletStore wallets;

    public CardVerifier(CardRepository cards, CardCrypto crypto, WalletStore wallets) {
        this.cards = cards;
        this.crypto = crypto;
        this.wallets = wallets;
    }

    /**
     * Numéro inconnu, mauvaise date ou CVV faux donnent tous CARTE_INVALIDE, sans préciser lequel :
     * un fraudeur ne doit pas savoir quelle information corriger.
     */
    public Result verify(CardPayment payment, Instant receivedAt) {
        if (!CardNumbers.isValid(payment.pan())) {
            return new Result(null, RefusalCode.CARTE_INVALIDE);
        }
        Optional<Card> found = cards.findByPanFingerprint(crypto.fingerprint(payment.pan()));
        if (found.isEmpty()) {
            return new Result(null, RefusalCode.CARTE_INVALIDE);
        }
        Card card = found.get();
        boolean cvvMatches = CardCrypto.same(crypto.cvv(payment.pan(), card.getExpiry()), payment.cvv());
        if (!cvvMatches || !card.getExpiry().equals(payment.expiry())) {
            return new Result(card, RefusalCode.CARTE_INVALIDE);
        }
        return new Result(card, card.refusalReason(receivedAt).orElse(null));
    }

    /**
     * Paiement par téléphone. Le switch a vérifié le cryptogramme, mais la banque contrôle aussi, de son côté,
     * que cette carte est bien dans un téléphone. Sinon, un numéro volé suffirait, sans CVV.
     */
    public Result verify(ResolvedWalletPayment payment, Instant receivedAt) {
        Card card = cards.findByPanFingerprint(crypto.fingerprint(payment.pan())).orElse(null);
        if (card == null || !card.getExpiry().equals(payment.expiry())) {
            return new Result(card, RefusalCode.CARTE_INVALIDE);
        }
        if (!wallets.isActive(card.getId())) {
            return new Result(card, RefusalCode.CARTE_BLOQUEE);
        }
        return new Result(card, card.refusalReason(receivedAt).orElse(null));
    }

    /** refusal est null si la carte est utilisable. card est null si le numéro est inconnu. */
    public record Result(Card card, RefusalCode refusal) {
    }
}
