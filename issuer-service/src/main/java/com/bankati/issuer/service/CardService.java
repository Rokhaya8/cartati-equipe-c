package com.bankati.issuer.service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.crypto.CardCrypto;
import com.bankati.issuer.domain.AccountType;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.CardType;
import com.bankati.issuer.domain.Money;
import com.bankati.issuer.dto.CardLimitsRequest;
import com.bankati.issuer.dto.CardResponse;
import com.bankati.issuer.dto.CardSecrets;
import com.bankati.issuer.dto.IssueCardRequest;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.CardRepository;
import com.bankati.issuer.wallet.WalletStore;

@Service
@Transactional(readOnly = true)
public class CardService {

    private static final Logger log = LoggerFactory.getLogger(CardService.class);

    private final CardRepository cards;
    private final AccountRepository accounts;
    private final CardCrypto crypto;
    private final CardFactory factory;
    private final CardViewer viewer;
    private final WalletStore wallets;
    private final CardProperties properties;

    public CardService(CardRepository cards, AccountRepository accounts, CardCrypto crypto, CardFactory factory,
                       CardViewer viewer, WalletStore wallets, CardProperties properties) {
        this.cards = cards;
        this.accounts = accounts;
        this.crypto = crypto;
        this.factory = factory;
        this.viewer = viewer;
        this.wallets = wallets;
        this.properties = properties;
    }

    /** L'agent ne reçoit que le numéro masqué. Seul le porteur peut voir sa carte en entier. */
    @Transactional
    public CardResponse issue(IssueCardRequest request, UUID agentId) {
        accounts.findById(request.accountId()).filter(a -> a.getType() == AccountType.COURANT)
                .orElseThrow(() -> BusinessException.notFound("Compte introuvable"));
        BigDecimal daily = limit(request.dailyLimit(), properties.defaultDailyLimit());
        BigDecimal monthly = limit(request.monthlyLimit(), properties.defaultMonthlyLimit());
        checkLimits(daily, monthly);

        YearMonth expiry = YearMonth.now(ZoneOffset.UTC).plusYears(properties.validityYears());
        Card card = cards.save(factory.create(CardType.CLASSIQUE, properties.binClassic(), request.accountId(), expiry, daily,
                monthly, agentId));
        log.info("Carte émise id={} numéro={} par={}", card.getId(), card.getMaskedPan(), agentId);
        return viewer.view(card);
    }

    public List<CardResponse> findByOwner(UUID ownerId) {
        return cards.findByOwner(ownerId).stream().map(viewer::view).toList();
    }

    public CardSecrets reveal(UUID cardId, UUID ownerId) {
        Card card = ownedCard(cardId, ownerId);
        String pan = crypto.decryptPan(card.getPanEncrypted(), card.getId());
        log.info("Carte affichée à son porteur id={}", cardId);
        return new CardSecrets(pan, card.getExpiry(), crypto.cvv(pan, card.getExpiry()));
    }

    @Transactional
    public CardResponse block(UUID cardId, UUID ownerId) {
        Card card = ownedCard(cardId, ownerId);
        card.block();
        wallets.removeAll(card);
        return changed(card, ownerId);
    }

    @Transactional
    public CardResponse unblock(UUID cardId, UUID ownerId) {
        Card card = ownedCard(cardId, ownerId);
        card.unblock();
        return changed(card, ownerId);
    }

    @Transactional
    public CardResponse opposeAsOwner(UUID cardId, UUID ownerId) {
        Card card = ownedCard(cardId, ownerId);
        card.oppose();
        wallets.removeAll(card);
        return changed(card, ownerId);
    }

    /** Le client a perdu sa carte et téléphone à sa banque. */
    @Transactional
    public CardResponse opposeAsAgent(UUID cardId, UUID agentId) {
        Card card = cards.findById(cardId).orElseThrow(() -> BusinessException.notFound("Carte introuvable"));
        card.oppose();
        wallets.removeAll(card);
        return changed(card, agentId);
    }

    /** Un plafond plus bas que ce qui est déjà dépensé est permis : les paiements suivants seront refusés. */
    @Transactional
    public CardResponse changeLimits(UUID cardId, UUID ownerId, CardLimitsRequest request) {
        Card card = ownedCard(cardId, ownerId);
        if (card.isVirtual()) {
            throw BusinessException.invalidLimits("Le montant d'une carte virtuelle est fixé à sa création.");
        }
        BigDecimal daily = Money.fromCents(request.dailyLimit());
        BigDecimal monthly = Money.fromCents(request.monthlyLimit());
        checkLimits(daily, monthly);
        card.changeLimits(daily, monthly);
        log.info("Plafonds modifiés carte={} jour={} mois={} par={}", cardId, daily, monthly, ownerId);
        return viewer.view(card);
    }

    private void checkLimits(BigDecimal daily, BigDecimal monthly) {
        if (daily.compareTo(monthly) > 0) {
            throw BusinessException.invalidLimits("Le plafond du jour ne peut pas dépasser celui du mois.");
        }
        if (daily.compareTo(properties.maxDailyLimit()) > 0 || monthly.compareTo(properties.maxMonthlyLimit()) > 0) {
            throw BusinessException.invalidLimits("La banque autorise au maximum %.0f DH par jour et %.0f DH par mois."
                    .formatted(properties.maxDailyLimit(), properties.maxMonthlyLimit()));
        }
    }

    private Card ownedCard(UUID cardId, UUID ownerId) {
        return cards.findByIdAndOwner(cardId, ownerId)
                .orElseThrow(() -> BusinessException.notFound("Carte introuvable"));
    }

    private CardResponse changed(Card card, UUID by) {
        log.info("Carte id={} état={} par={}", card.getId(), card.getStatus(), by);
        return viewer.view(card);
    }

    private static BigDecimal limit(Long cents, BigDecimal defaultValue) {
        return cents == null ? defaultValue : Money.fromCents(cents);
    }
}
