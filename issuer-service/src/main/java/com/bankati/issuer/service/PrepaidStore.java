package com.bankati.issuer.service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.AccountType;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.CardStatus;
import com.bankati.issuer.domain.CardType;
import com.bankati.issuer.domain.Transfer;
import com.bankati.issuer.domain.TransferType;
import com.bankati.issuer.domain.VerificationLevel;
import com.bankati.issuer.dto.CardResponse;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.CardRepository;
import com.bankati.issuer.repository.TransferRepository;
import com.bankati.issuer.wallet.WalletStore;

/**
 * Carte prépayée, partie base de données. Chaque méthode est UNE transaction.
 *
 * Le compte prépayé est toujours verrouillé AVANT le compte bancaire. Si deux opérations prenaient
 * les verrous dans un ordre différent, elles pourraient s'attendre l'une l'autre pour toujours.
 */
@Component
class PrepaidStore {

    private static final Logger log = LoggerFactory.getLogger(PrepaidStore.class);

    private final AccountRepository accounts;
    private final CardRepository cards;
    private final TransferRepository transfers;
    private final CardFactory factory;
    private final CardViewer viewer;
    private final WalletStore wallets;
    private final CardProperties properties;

    PrepaidStore(AccountRepository accounts, CardRepository cards, TransferRepository transfers, CardFactory factory,
                 CardViewer viewer, WalletStore wallets, CardProperties properties) {
        this.accounts = accounts;
        this.cards = cards;
        this.transfers = transfers;
        this.factory = factory;
        this.viewer = viewer;
        this.wallets = wallets;
        this.properties = properties;
    }

    @Transactional
    CardResponse issue(String accountNumber, UUID ownerId, String holderName, VerificationLevel level, UUID agentId) {
        Account account = accounts.saveAndFlush(
                Account.openPrepaid(accountNumber, ownerId, holderName, level, agentId));
        YearMonth expiry = YearMonth.now(ZoneOffset.UTC).plusYears(properties.validityYears());
        Card card = cards.save(factory.create(CardType.PREPAYEE, properties.prepaid().bin(), account.getId(), expiry,
                properties.defaultDailyLimit(), properties.defaultMonthlyLimit(), agentId));
        log.info("Carte prépayée émise id={} numéro={} niveau={} par={}", card.getId(), card.getMaskedPan(), level,
                agentId);
        return viewer.view(card);
    }

    @Transactional
    CardResponse verifyIdentity(UUID cardId, UUID agentId) {
        Card card = prepaid(cards.findById(cardId).orElse(null));
        openAccount(card).verifyIdentity();
        log.info("Identité vérifiée carte={} par={}", cardId, agentId);
        return viewer.view(card);
    }

    /**
     * Une recharge et un paiement arrivés ensemble prennent le même verrou : ils passent l'un après l'autre.
     *
     * @param ownerId       client qui recharge, ou null si un agent encaisse des espèces
     * @param fromAccountId compte bancaire débité, ou null pour des espèces
     */
    @Transactional
    CardResponse topUp(UUID topUpId, UUID cardId, UUID ownerId, UUID fromAccountId, BigDecimal amount, UUID by) {
        Card card = prepaid((ownerId == null ? cards.findById(cardId) : cards.findByIdAndOwner(cardId, ownerId))
                .orElse(null));
        Account account = openAccount(card);
        Transfer existing = transfers.findById(topUpId).orElse(null);
        if (existing != null) {
            if (!existing.isSameTopUp(cardId, fromAccountId, amount)) {
                throw BusinessException.conflict("IDEMPOTENCY_CONFLICT", "Recharge déjà reçue avec un contenu différent");
            }
            log.info("Recharge déjà faite, même réponse renvoyée");
            return viewer.view(card);
        }
        if (card.getStatus() == CardStatus.OPPOSEE) {
            throw BusinessException.conflict("CARD_OPPOSED", "Une carte en opposition ne peut plus être rechargée");
        }
        BigDecimal room = properties.prepaid().maxBalance(account.getVerificationLevel()).subtract(account.getBalance());
        if (amount.compareTo(room) > 0) {
            throw BusinessException.unprocessable("PREPAID_CEILING_EXCEEDED",
                    "Cette carte peut encore recevoir %s DH au maximum.".formatted(text(room.max(BigDecimal.ZERO))));
        }
        if (fromAccountId != null) {
            Account source = bankAccount(fromAccountId, ownerId);
            if (!source.canReserve(amount)) {
                throw BusinessException.unprocessable("INSUFFICIENT_FUNDS",
                        "Il reste %s DH disponibles sur votre compte.".formatted(text(source.available())));
            }
            source.withdraw(amount);
        }
        account.credit(amount);
        transfers.save(new Transfer(topUpId, TransferType.RECHARGE, cardId, fromAccountId, account.getId(), amount, by));
        log.info("Carte prépayée rechargée carte={} montant={} espèces={} par={}", cardId, amount,
                fromAccountId == null, by);
        return viewer.view(card);
    }

    /** Le solde retourne au client. Refusé tant qu'un paiement est réservé : le commerçant attend cet argent. */
    @Transactional
    CardResponse close(UUID cardId, UUID ownerId, UUID toAccountId) {
        Card card = prepaid(cards.findByIdAndOwner(cardId, ownerId).orElse(null));
        Account account = openAccount(card);
        if (account.getReserved().signum() > 0) {
            throw BusinessException.conflict("PAYMENTS_PENDING",
                    "Un paiement n'est pas encore terminé. Réessayez quand il sera débité ou annulé.");
        }
        Account target = bankAccount(toAccountId, ownerId);
        BigDecimal balance = account.getBalance();
        if (balance.signum() > 0) {
            account.withdraw(balance);
            target.credit(balance);
            transfers.save(new Transfer(UUID.randomUUID(), TransferType.CLOTURE, cardId, account.getId(),
                    target.getId(), balance, ownerId));
        }
        account.close(target.getId());
        card.close();
        wallets.removeAll(card);
        log.info("Carte prépayée clôturée carte={} solde rendu={}", cardId, balance);
        return viewer.view(card);
    }

    private Card prepaid(Card card) {
        if (card == null || card.getType() != CardType.PREPAYEE) {
            throw BusinessException.notFound("Carte prépayée introuvable");
        }
        return card;
    }

    private Account openAccount(Card card) {
        Account account = accounts.findByIdForUpdate(card.getAccountId()).orElseThrow();
        if (account.isClosed()) {
            throw BusinessException.conflict("CARD_CLOSED", "Cette carte est clôturée");
        }
        return account;
    }

    /** Le compte d'un autre client est « introuvable ». */
    private Account bankAccount(UUID accountId, UUID ownerId) {
        return accounts.findByIdForUpdate(accountId)
                .filter(a -> a.getType() == AccountType.COURANT && a.getOwnerId().equals(ownerId))
                .orElseThrow(() -> BusinessException.notFound("Compte introuvable"));
    }

    private static String text(BigDecimal amount) {
        return amount.toPlainString().replace('.', ',');
    }
}
