package com.bankati.issuer.service;

import org.springframework.stereotype.Component;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.dto.CardResponse;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.AuthorizationRepository;
import com.bankati.issuer.wallet.WalletStore;

/** Prépare une carte pour l'affichage, avec le solde d'une prépayée ou la consommation d'une virtuelle. */
@Component
class CardViewer {

    private final AccountRepository accounts;
    private final AuthorizationRepository authorizations;
    private final WalletStore wallets;
    private final CardProperties properties;

    CardViewer(AccountRepository accounts, AuthorizationRepository authorizations, WalletStore wallets,
               CardProperties properties) {
        this.accounts = accounts;
        this.authorizations = authorizations;
        this.wallets = wallets;
        this.properties = properties;
    }

    CardResponse view(Card card) {
        String walletToken = wallets.tokenEnd(card.getId());
        return switch (card.getType()) {
            case CLASSIQUE -> CardResponse.of(card, walletToken, null, null);
            case PREPAYEE -> {
                Account account = accounts.findById(card.getAccountId()).orElseThrow();
                yield CardResponse.of(card, walletToken, CardResponse.Prepaid.of(account,
                        properties.prepaid().maxBalance(account.getVerificationLevel())), null);
            }
            case VIRTUELLE -> CardResponse.of(card, null, null, CardResponse.Virtual.of(card,
                    authorizations.totalAcceptedSince(card.getId(), card.getCreatedAt())));
        };
    }
}
