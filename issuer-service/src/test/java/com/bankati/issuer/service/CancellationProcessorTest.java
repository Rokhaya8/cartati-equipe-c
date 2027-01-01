package com.bankati.issuer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bankati.issuer.crypto.CardCrypto;
import com.bankati.issuer.crypto.CardNumbers;
import com.bankati.issuer.crypto.KeyProperties;
import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.Authorization;
import com.bankati.issuer.domain.CancellationReason;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.CardType;
import com.bankati.issuer.domain.Channel;
import com.bankati.issuer.domain.RefusalCode;
import com.bankati.issuer.domain.TransactionStatus;
import com.bankati.issuer.dto.internal.AuthorizationRequest;
import com.bankati.issuer.dto.internal.AuthorizationResponse;
import com.bankati.issuer.dto.internal.CancellationRequest;
import com.bankati.issuer.dto.internal.CancellationResponse;
import com.bankati.issuer.dto.internal.CardPayment;
import com.bankati.issuer.dto.internal.Merchant;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.AuthorizationRepository;
import com.bankati.issuer.repository.CardRepository;
import com.bankati.issuer.repository.PaymentAuthenticationRepository;
import com.bankati.issuer.wallet.WalletStore;

/**
 * CFL-56 : annulation (reversal) envoyée par le switch quand il n'a pas reçu la réponse à temps.
 * Le montant réservé doit être rendu une seule fois, et une demande arrivée après son annulation
 * ne doit rien réserver.
 */
class CancellationProcessorTest {

    private static final String PAN = "9999013115803634";
    private static final UUID MERCHANT = UUID.randomUUID();

    private final CardCrypto crypto = new CardCrypto(new KeyProperties(key(), key(), key(), key()));
    private final AuthorizationRepository authorizations = mock(AuthorizationRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);

    private CancellationProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new CancellationProcessor(authorizations, accounts);
        when(authorizations.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void authorized_payment_is_cancelled_and_reserved_amount_is_released() {
        Account account = account("1000.00");
        Authorization authorization = authorized(account, "150.00");

        CancellationResponse response = processor.cancel(timeout(authorization.getTransactionId()));

        assertThat(response.status()).isEqualTo(TransactionStatus.ANNULEE);
        assertThat(response.transactionKnown()).isTrue();
        assertThat(account.getReserved()).isEqualByComparingTo("0.00");
        assertThat(account.getBalance()).isEqualByComparingTo("1000.00");
    }

    @Test
    void cancellation_sent_twice_releases_the_amount_only_once() {
        Account account = account("1000.00");
        account.reserve(new BigDecimal("50.00")); // un autre paiement en cours, qui doit rester réservé
        Authorization authorization = authorized(account, "150.00");

        processor.cancel(timeout(authorization.getTransactionId()));
        CancellationResponse second = processor.cancel(timeout(authorization.getTransactionId()));

        assertThat(second.status()).isEqualTo(TransactionStatus.ANNULEE);
        assertThat(account.getReserved()).isEqualByComparingTo("50.00");
    }

    @Test
    void cancellation_received_before_the_request_is_remembered() {
        UUID transactionId = UUID.randomUUID();
        when(authorizations.findByTransactionIdForUpdate(transactionId)).thenReturn(Optional.empty());

        CancellationResponse response = processor.cancel(timeout(transactionId));

        assertThat(response.status()).isEqualTo(TransactionStatus.ANNULEE);
        assertThat(response.transactionKnown()).isFalse();
        verify(authorizations).save(any(Authorization.class));
        verify(accounts, never()).findByIdForUpdate(any());
    }

    @Test
    void late_request_after_its_cancellation_reserves_nothing() {
        Account account = account("1000.00");
        Card card = card(account);
        AuthorizationRequest request = new AuthorizationRequest(UUID.randomUUID(), 15_000L, "MAD", Channel.TERMINAL,
                new Merchant(MERCHANT, "Boutique", "MA"),
                new CardPayment(PAN, card.getExpiry(), crypto.cvv(PAN, card.getExpiry())), Instant.now());
        Authorization cancelled = Authorization.cancelledBeforeRequest(request.transactionId(), CancellationReason.TIMEOUT);
        when(authorizations.findByTransactionId(request.transactionId())).thenReturn(Optional.of(cancelled));
        AuthorizationProcessor authorizationProcessor = new AuthorizationProcessor(authorizations,
                mock(PaymentAuthenticationRepository.class), mock(CardRepository.class), accounts,
                new CardVerifier(mock(CardRepository.class), crypto, mock(WalletStore.class)), crypto,
                new OtpProperties(Duration.ofMinutes(5), 3, Duration.ofMinutes(10)));

        AuthorizationResponse response = authorizationProcessor.decide(request);

        assertThat(response.status()).isEqualTo(TransactionStatus.ANNULEE);
        assertThat(account.getReserved()).isEqualByComparingTo("0.00");
    }

    @Test
    void refused_payment_stays_refused() {
        Account account = account("100.00");
        Authorization authorization = new Authorization(UUID.randomUUID(), "hash", new BigDecimal("150.00"), "MAD",
                Channel.TERMINAL, MERCHANT, "Boutique", "MA", card(account));
        authorization.refuse(RefusalCode.SOLDE_INSUFFISANT);
        when(authorizations.findByTransactionIdForUpdate(authorization.getTransactionId()))
                .thenReturn(Optional.of(authorization));

        CancellationResponse response = processor.cancel(timeout(authorization.getTransactionId()));

        assertThat(response.status()).isEqualTo(TransactionStatus.REFUSEE);
        assertThat(response.refusalCode()).isEqualTo(RefusalCode.SOLDE_INSUFFISANT);
        verify(accounts, never()).findByIdForUpdate(any());
    }

    @Test
    void captured_payment_cannot_be_cancelled() {
        Account account = account("1000.00");
        Authorization authorization = authorized(account, "150.00");
        authorization.capture(LocalDate.now());

        assertThatThrownBy(() -> processor.cancel(timeout(authorization.getTransactionId())))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getCode())
                .isEqualTo("INVALID_TRANSITION");
    }

    /** Paiement accepté : le montant est mis de côté sur le compte, comme le fait AuthorizationProcessor. */
    private Authorization authorized(Account account, String amount) {
        Authorization authorization = new Authorization(UUID.randomUUID(), "hash", new BigDecimal(amount), "MAD",
                Channel.TERMINAL, MERCHANT, "Boutique", "MA", card(account));
        account.reserve(new BigDecimal(amount));
        authorization.accept("123456");
        when(authorizations.findByTransactionIdForUpdate(authorization.getTransactionId()))
                .thenReturn(Optional.of(authorization));
        return authorization;
    }

    private Account account(String balance) {
        Account account = Account.open("MA0000000001", UUID.randomUUID(), "Porteur Test", new BigDecimal(balance),
                UUID.randomUUID());
        when(accounts.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        return account;
    }

    private Card card(Account account) {
        UUID id = UUID.randomUUID();
        return Card.issue(id, CardType.CLASSIQUE, account.getId(), crypto.encryptPan(PAN, id),
                crypto.fingerprint(PAN), CardNumbers.mask(PAN), YearMonth.now().plusYears(3),
                new BigDecimal("500.00"), new BigDecimal("2000.00"), UUID.randomUUID());
    }

    private static CancellationRequest timeout(UUID transactionId) {
        return new CancellationRequest(transactionId, CancellationReason.TIMEOUT, Instant.now());
    }

    private static String key() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
