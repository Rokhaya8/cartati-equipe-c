package com.bankati.issuer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.Card;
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
 * CFL-60 : recharge d'une carte prépayée, depuis le compte bancaire du client ou en espèces au guichet.
 * Une recharge renvoyée avec le même identifiant n'est faite qu'une fois, et le solde maximum est respecté.
 */
class PrepaidTopUpTest {

    private static final UUID OWNER = UUID.randomUUID();
    private static final UUID AGENT = UUID.randomUUID();

    private final AccountRepository accounts = mock(AccountRepository.class);
    private final CardRepository cards = mock(CardRepository.class);
    private final TransferRepository transfers = mock(TransferRepository.class);
    private final AtomicReference<Transfer> lastTransfer = new AtomicReference<>();

    private PrepaidStore store;
    private Account prepaidAccount;
    private Account bankAccount;
    private Card card;

    @BeforeEach
    void setUp() {
        // Solde maximum : 2 000 DH pour une carte anonyme, 20 000 DH pour une carte vérifiée.
        CardProperties properties = new CardProperties(3, null, null, null, null, "999901",
                new CardProperties.Prepaid("999902", new BigDecimal("2000.00"), new BigDecimal("20000.00")), null);
        store = new PrepaidStore(accounts, cards, transfers, mock(CardFactory.class), mock(CardViewer.class),
                mock(WalletStore.class), properties);

        prepaidAccount = Account.openPrepaid("MA0000000002", OWNER, "Porteur Test", VerificationLevel.ANONYME, AGENT);
        bankAccount = Account.open("MA0000000001", OWNER, "Porteur Test", new BigDecimal("500.00"), AGENT);
        when(accounts.findByIdForUpdate(prepaidAccount.getId())).thenReturn(Optional.of(prepaidAccount));
        when(accounts.findByIdForUpdate(bankAccount.getId())).thenReturn(Optional.of(bankAccount));

        UUID cardId = UUID.randomUUID();
        card = Card.issue(cardId, CardType.PREPAYEE, prepaidAccount.getId(), "chiffre", "empreinte",
                "999902******1234", YearMonth.now().plusYears(3), new BigDecimal("500.00"), new BigDecimal("2000.00"),
                AGENT);
        when(cards.findById(cardId)).thenReturn(Optional.of(card));
        when(cards.findByIdAndOwner(cardId, OWNER)).thenReturn(Optional.of(card));

        // Le dépôt des recharges retrouve une recharge déjà enregistrée par son identifiant.
        when(transfers.save(any())).thenAnswer(invocation -> {
            lastTransfer.set(invocation.getArgument(0));
            return invocation.getArgument(0);
        });
        when(transfers.findById(any())).thenAnswer(invocation -> Optional.ofNullable(lastTransfer.get())
                .filter(t -> t.getId().equals(invocation.getArgument(0))));
    }

    @Test
    void top_up_from_the_bank_account_moves_the_money_to_the_card() {
        store.topUp(UUID.randomUUID(), card.getId(), OWNER, bankAccount.getId(), new BigDecimal("100.00"), OWNER);

        assertThat(prepaidAccount.getBalance()).isEqualByComparingTo("100.00");
        assertThat(bankAccount.getBalance()).isEqualByComparingTo("400.00");
        verify(transfers).save(argThat((Transfer t) -> t.getType() == TransferType.RECHARGE
                && bankAccount.getId().equals(t.getFromAccountId())));
    }

    @Test
    void cash_top_up_at_the_counter_credits_the_card_only() {
        store.topUp(UUID.randomUUID(), card.getId(), null, null, new BigDecimal("300.00"), AGENT);

        assertThat(prepaidAccount.getBalance()).isEqualByComparingTo("300.00");
        assertThat(bankAccount.getBalance()).isEqualByComparingTo("500.00");
        verify(transfers).save(argThat((Transfer t) -> t.getFromAccountId() == null));
    }

    @Test
    void same_top_up_sent_twice_is_credited_once() {
        UUID topUpId = UUID.randomUUID();

        store.topUp(topUpId, card.getId(), OWNER, bankAccount.getId(), new BigDecimal("100.00"), OWNER);
        store.topUp(topUpId, card.getId(), OWNER, bankAccount.getId(), new BigDecimal("100.00"), OWNER);

        assertThat(prepaidAccount.getBalance()).isEqualByComparingTo("100.00");
        assertThat(bankAccount.getBalance()).isEqualByComparingTo("400.00");
        verify(transfers, times(1)).save(any());
    }

    @Test
    void same_top_up_id_with_another_amount_is_rejected() {
        UUID topUpId = UUID.randomUUID();
        store.topUp(topUpId, card.getId(), OWNER, bankAccount.getId(), new BigDecimal("100.00"), OWNER);

        assertRejected(() -> store.topUp(topUpId, card.getId(), OWNER, bankAccount.getId(),
                new BigDecimal("200.00"), OWNER), "IDEMPOTENCY_CONFLICT");
        assertThat(prepaidAccount.getBalance()).isEqualByComparingTo("100.00");
    }

    @Test
    void anonymous_card_cannot_go_above_its_maximum_balance() {
        prepaidAccount.credit(new BigDecimal("1950.00"));

        assertRejected(() -> store.topUp(UUID.randomUUID(), card.getId(), null, null, new BigDecimal("100.00"), AGENT),
                "PREPAID_CEILING_EXCEEDED");
        assertThat(prepaidAccount.getBalance()).isEqualByComparingTo("1950.00");
    }

    @Test
    void top_up_larger_than_the_bank_balance_is_refused() {
        assertRejected(() -> store.topUp(UUID.randomUUID(), card.getId(), OWNER, bankAccount.getId(),
                new BigDecimal("600.00"), OWNER), "INSUFFICIENT_FUNDS");
        assertThat(bankAccount.getBalance()).isEqualByComparingTo("500.00");
        verify(transfers, never()).save(any());
    }

    @Test
    void opposed_card_cannot_be_topped_up() {
        card.oppose();

        assertRejected(() -> store.topUp(UUID.randomUUID(), card.getId(), null, null, new BigDecimal("100.00"), AGENT),
                "CARD_OPPOSED");
        assertThat(prepaidAccount.getBalance()).isEqualByComparingTo("0.00");
    }

    private static void assertRejected(ThrowingCallable action, String code) {
        assertThatThrownBy(action)
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getCode())
                .isEqualTo(code);
    }
}
