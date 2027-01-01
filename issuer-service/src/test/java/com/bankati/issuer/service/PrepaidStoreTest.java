package com.bankati.issuer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.CardStatus;
import com.bankati.issuer.domain.CardType;
import com.bankati.issuer.domain.Transfer;
import com.bankati.issuer.domain.TransferType;
import com.bankati.issuer.domain.VerificationLevel;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.CardRepository;
import com.bankati.issuer.repository.TransferRepository;
import com.bankati.issuer.wallet.WalletStore;

/**
 * CFL-59 : règles de la carte prépayée. Pas de découvert, solde maximum selon le niveau d'identification,
 * et solde rendu au client à la clôture.
 */
class PrepaidStoreTest {

    private static final UUID OWNER = UUID.randomUUID();

    private final AccountRepository accounts = mock(AccountRepository.class);
    private final CardRepository cards = mock(CardRepository.class);
    private final TransferRepository transfers = mock(TransferRepository.class);

    private PrepaidStore store;
    private Account prepaidAccount;
    private Account bankAccount;
    private Card card;

    @BeforeEach
    void setUp() {
        store = new PrepaidStore(accounts, cards, transfers, mock(CardFactory.class), mock(CardViewer.class),
                mock(WalletStore.class), null);

        prepaidAccount = Account.openPrepaid("MA0000000002", OWNER, "Porteur Test", VerificationLevel.ANONYME,
                UUID.randomUUID());
        prepaidAccount.credit(new BigDecimal("80.00"));
        bankAccount = Account.open("MA0000000001", OWNER, "Porteur Test", new BigDecimal("500.00"), UUID.randomUUID());
        when(accounts.findByIdForUpdate(prepaidAccount.getId())).thenReturn(Optional.of(prepaidAccount));
        when(accounts.findByIdForUpdate(bankAccount.getId())).thenReturn(Optional.of(bankAccount));

        UUID cardId = UUID.randomUUID();
        card = Card.issue(cardId, CardType.PREPAYEE, prepaidAccount.getId(), "chiffre", "empreinte",
                "999902******1234", YearMonth.now().plusYears(3), new BigDecimal("500.00"), new BigDecimal("2000.00"),
                UUID.randomUUID());
        when(cards.findById(cardId)).thenReturn(Optional.of(card));
        when(cards.findByIdAndOwner(cardId, OWNER)).thenReturn(Optional.of(card));
    }

    @Test
    void prepaid_card_has_no_overdraft() {
        assertThat(prepaidAccount.canReserve(new BigDecimal("80.00"))).isTrue();
        assertThat(prepaidAccount.canReserve(new BigDecimal("80.01"))).isFalse();
    }

    @Test
    void identity_check_moves_the_card_to_the_verified_level() {
        store.verifyIdentity(card.getId(), UUID.randomUUID());

        assertThat(prepaidAccount.getVerificationLevel()).isEqualTo(VerificationLevel.VERIFIEE);
    }

    @Test
    void closing_returns_the_balance_to_the_bank_account() {
        store.close(card.getId(), OWNER, bankAccount.getId());

        assertThat(prepaidAccount.getBalance()).isEqualByComparingTo("0.00");
        assertThat(bankAccount.getBalance()).isEqualByComparingTo("580.00");
        assertThat(prepaidAccount.isClosed()).isTrue();
        assertThat(card.getStatus()).isEqualTo(CardStatus.CLOTUREE);
        verify(transfers).save(argThat((Transfer t) -> t.getType() == TransferType.CLOTURE
                && t.getAmount().compareTo(new BigDecimal("80.00")) == 0));
    }

    @Test
    void closing_is_refused_while_a_payment_is_reserved() {
        prepaidAccount.reserve(new BigDecimal("30.00"));

        assertThatThrownBy(() -> store.close(card.getId(), OWNER, bankAccount.getId()))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getCode())
                .isEqualTo("PAYMENTS_PENDING");
        assertThat(prepaidAccount.isClosed()).isFalse();
        verify(transfers, never()).save(any());
    }

    @Test
    void balance_cannot_be_sent_to_another_clients_account() {
        Account someoneElse = Account.open("MA0000000003", UUID.randomUUID(), "Autre Client", new BigDecimal("10.00"),
                UUID.randomUUID());
        when(accounts.findByIdForUpdate(someoneElse.getId())).thenReturn(Optional.of(someoneElse));

        assertThatThrownBy(() -> store.close(card.getId(), OWNER, someoneElse.getId()))
                .isInstanceOf(BusinessException.class);
        assertThat(someoneElse.getBalance()).isEqualByComparingTo("10.00");
        assertThat(prepaidAccount.getBalance()).isEqualByComparingTo("80.00");
    }
}
