package com.bankati.issuer.service;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.AccountType;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.CardType;
import com.bankati.issuer.domain.Money;
import com.bankati.issuer.dto.CardResponse;
import com.bankati.issuer.dto.VirtualCardRequest;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.CardRepository;

/** Cartes virtuelles temporaires, créées et supprimées par le client depuis son application. */
@Service
public class VirtualCardService {

    private static final Logger log = LoggerFactory.getLogger(VirtualCardService.class);

    private final AccountRepository accounts;
    private final CardRepository cards;
    private final CardFactory factory;
    private final CardViewer viewer;
    private final CardProperties.Virtual properties;

    public VirtualCardService(AccountRepository accounts, CardRepository cards, CardFactory factory,
                              CardViewer viewer, CardProperties properties) {
        this.accounts = accounts;
        this.cards = cards;
        this.factory = factory;
        this.viewer = viewer;
        this.properties = properties.virtual();
    }

    @Transactional
    public CardResponse create(VirtualCardRequest request, UUID ownerId) {
        // Le verrou évite que deux créations simultanées dépassent ensemble le nombre de cartes permis.
        Account account = accounts.findByIdForUpdate(request.accountId())
                .filter(a -> a.getType() == AccountType.COURANT && a.getOwnerId().equals(ownerId))
                .orElseThrow(() -> BusinessException.notFound("Compte introuvable"));
        BigDecimal maxAmount = Money.fromCents(request.maxAmount());
        if (maxAmount.compareTo(properties.maxAmount()) > 0) {
            throw BusinessException.invalidLimits(
                    "Une carte virtuelle est limitée à %.0f DH.".formatted(properties.maxAmount()));
        }
        Instant now = Instant.now();
        if (cards.countLiveVirtual(account.getId(), now) >= properties.maxLive()) {
            throw BusinessException.conflict("TOO_MANY_VIRTUAL_CARDS",
                    "Vous avez déjà %d cartes virtuelles en cours. Supprimez-en une.".formatted(properties.maxLive()));
        }
        Instant expiresAt = now.plus(Duration.ofHours(request.validityHours())).truncatedTo(ChronoUnit.SECONDS);
        // Le commerçant demande un mois d'expiration : c'est celui où la carte s'arrête.
        YearMonth expiry = YearMonth.from(expiresAt.atOffset(ZoneOffset.UTC));
        Card card = factory.create(CardType.VIRTUELLE, properties.bin(), account.getId(), expiry, maxAmount, maxAmount,
                ownerId);
        card.restrict(maxAmount, expiresAt, request.singleUse(), request.singleMerchant());
        cards.save(card);
        log.info("Carte virtuelle créée id={} numéro={} maximum={} expire={} usage unique={} un commerçant={}",
                card.getId(), card.getMaskedPan(), maxAmount, expiresAt, request.singleUse(), request.singleMerchant());
        return viewer.view(card);
    }

    /** Les paiements déjà acceptés restent valables, et un remboursement ira sur le compte rattaché. */
    @Transactional
    public CardResponse close(UUID cardId, UUID ownerId) {
        Card card = cards.findByIdAndOwner(cardId, ownerId).filter(Card::isVirtual)
                .orElseThrow(() -> BusinessException.notFound("Carte virtuelle introuvable"));
        card.close();
        log.info("Carte virtuelle supprimée id={}", cardId);
        return viewer.view(card);
    }
}
