package com.bankati.issuer.wallet;

import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.crypto.CardCrypto;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.repository.CardRepository;

/** Portefeuille mobile, partie base de données. Transactions courtes, sans appel réseau. */
@Component
public class WalletStore {

    private static final Logger log = LoggerFactory.getLogger(WalletStore.class);

    private final WalletTokenRepository wallets;
    private final CardRepository cards;
    private final CardCrypto crypto;

    public WalletStore(WalletTokenRepository wallets, CardRepository cards, CardCrypto crypto) {
        this.wallets = wallets;
        this.cards = cards;
        this.crypto = crypto;
    }

    @Transactional(readOnly = true)
    public CardToTokenize read(UUID cardId, UUID ownerId) {
        Card card = usable(owned(cardId, ownerId));
        return new CardToTokenize(crypto.decryptPan(card.getPanEncrypted(), card.getId()), card.getExpiry(),
                card.getMaskedPan());
    }

    /**
     * Le verrou sur la carte règle deux cas : deux téléphones ajoutés en même temps,
     * et une carte bloquée pendant l'ajout.
     */
    @Transactional
    public void activate(String token, UUID cardId) {
        usable(cards.findByIdForUpdate(cardId).orElseThrow());
        wallets.findByCardIdAndRemovedAtIsNull(cardId).ifPresent(WalletToken::remove);
        wallets.flush();
        wallets.save(new WalletToken(token, cardId));
        log.info("Carte ajoutée à un téléphone id={}", cardId);
    }

    /** Jeton créé chez B mais refusé ici : on le garde comme « retiré », pour qu'il soit effacé là-bas. */
    @Transactional
    public void discard(String token, UUID cardId) {
        WalletToken wallet = new WalletToken(token, cardId);
        wallet.remove();
        wallets.save(wallet);
    }

    @Transactional
    public void remove(UUID cardId, UUID ownerId) {
        removeAll(owned(cardId, ownerId));
    }

    /** Appelé aussi quand la carte est bloquée, mise en opposition ou clôturée, dans la même transaction. */
    @Transactional
    public void removeAll(Card card) {
        // Écrit d'abord l'état de la carte : cela prend son verrou, et un ajout en cours se termine avant la suite.
        cards.saveAndFlush(card);
        cards.findByIdForUpdate(card.getId());
        wallets.findByCardIdAndRemovedAtIsNull(card.getId()).ifPresent(wallet -> {
            wallet.remove();
            log.info("Carte retirée du téléphone id={}", card.getId());
        });
    }

    /** Les 4 derniers caractères : un téléphone reconnaît ainsi si c'est encore lui qui a la carte. */
    public String tokenEnd(UUID cardId) {
        return wallets.findByCardIdAndRemovedAtIsNull(cardId)
                .map(wallet -> wallet.getToken().substring(wallet.getToken().length() - 4))
                .orElse(null);
    }

    public boolean isActive(UUID cardId) {
        return wallets.existsByCardIdAndRemovedAtIsNull(cardId);
    }

    @Transactional(readOnly = true)
    public List<String> toErase() {
        return wallets.findToErase(Instant.now(), Limit.of(20));
    }

    @Transactional
    public void erased(String token) {
        wallets.findById(token).orElseThrow().erased();
    }

    @Transactional
    public void eraseFailed(String token) {
        wallets.findById(token).orElseThrow().eraseFailed();
    }

    private Card owned(UUID cardId, UUID ownerId) {
        return cards.findByIdAndOwner(cardId, ownerId)
                .orElseThrow(() -> BusinessException.notFound("Carte introuvable"));
    }

    private static Card usable(Card card) {
        if (card.isVirtual()) {
            throw BusinessException.conflict("CARD_NOT_ELIGIBLE", "Une carte virtuelle ne va pas dans le téléphone");
        }
        if (card.refusalReason(Instant.now()).isPresent()) {
            throw BusinessException.conflict("CARD_NOT_ELIGIBLE",
                    "Seule une carte active peut être ajoutée au téléphone");
        }
        return card;
    }

    public record CardToTokenize(String pan, YearMonth expiry, String maskedPan) {

        @Override
        public String toString() {
            return "CardToTokenize[masqué]";
        }
    }
}
