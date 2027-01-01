package com.bankati.issuer.service;

import java.util.List;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

import com.bankati.issuer.client.UserDirectory;
import com.bankati.issuer.domain.Money;
import com.bankati.issuer.domain.VerificationLevel;
import com.bankati.issuer.dto.CardResponse;
import com.bankati.issuer.dto.CashTopUpRequest;
import com.bankati.issuer.dto.ClosePrepaidRequest;
import com.bankati.issuer.dto.PrepaidCardRequest;
import com.bankati.issuer.dto.TopUpRequest;
import com.bankati.issuer.dto.TransferResponse;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.repository.TransferRepository;

/** Cartes prépayées : émission au guichet, recharge, vérification d'identité, clôture. */
@Service
public class PrepaidService {

    private static final int LAST_TRANSFERS = 20;

    private final PrepaidStore store;
    private final TransferRepository transfers;
    private final UserDirectory users;
    private final AccountNumbers accountNumbers;

    public PrepaidService(PrepaidStore store, TransferRepository transfers, UserDirectory users,
                          AccountNumbers accountNumbers) {
        this.store = store;
        this.transfers = transfers;
        this.users = users;
        this.accountNumbers = accountNumbers;
    }

    public CardResponse issue(PrepaidCardRequest request, UUID agentId, String agentToken) {
        UserDirectory.UserView client = users.requireClient(request.ownerId(), agentToken);
        VerificationLevel level = request.identityVerified() ? VerificationLevel.VERIFIEE : VerificationLevel.ANONYME;
        try {
            return store.issue(accountNumbers.next(), client.id(), client.firstName() + " " + client.lastName(), level,
                    agentId);
        } catch (DataIntegrityViolationException ex) {
            // Index unique de la base : une seule carte anonyme ouverte par client.
            throw BusinessException.conflict("ANONYMOUS_CARD_EXISTS",
                    "Ce client a déjà une carte prépayée anonyme. Vérifiez son identité pour en émettre une autre.");
        }
    }

    public CardResponse verifyIdentity(UUID cardId, UUID agentId) {
        return store.verifyIdentity(cardId, agentId);
    }

    public CardResponse topUp(UUID cardId, TopUpRequest request, UUID ownerId) {
        return topUp(request.topUpId(), cardId, ownerId, request.accountId(), request.amount(), ownerId);
    }

    public CardResponse topUpInCash(UUID cardId, CashTopUpRequest request, UUID agentId) {
        return topUp(request.topUpId(), cardId, null, null, request.amount(), agentId);
    }

    public CardResponse close(UUID cardId, ClosePrepaidRequest request, UUID ownerId) {
        return store.close(cardId, ownerId, request.accountId());
    }

    public List<TransferResponse> transfers(UUID ownerId) {
        return transfers.findByOwner(ownerId, Limit.of(LAST_TRANSFERS)).stream().map(TransferResponse::of).toList();
    }

    private CardResponse topUp(UUID topUpId, UUID cardId, UUID ownerId, UUID fromAccountId, long cents, UUID by) {
        try {
            return store.topUp(topUpId, cardId, ownerId, fromAccountId, Money.fromCents(cents), by);
        } catch (DataIntegrityViolationException ex) {
            // Même identifiant reçu au même instant pour une autre carte : une seule des deux recharges est passée.
            throw BusinessException.conflict("IDEMPOTENCY_CONFLICT", "Recharge déjà reçue avec un contenu différent");
        }
    }
}
