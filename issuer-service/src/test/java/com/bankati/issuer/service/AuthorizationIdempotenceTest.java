package com.bankati.issuer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

import com.bankati.issuer.crypto.CardCrypto;
import com.bankati.issuer.crypto.CardNumbers;
import com.bankati.issuer.crypto.KeyProperties;
import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.Authorization;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.CardType;
import com.bankati.issuer.domain.Channel;
import com.bankati.issuer.domain.TransactionStatus;
import com.bankati.issuer.dto.internal.AuthorizationRequest;
import com.bankati.issuer.dto.internal.AuthorizationResponse;
import com.bankati.issuer.dto.internal.CardPayment;
import com.bankati.issuer.dto.internal.Merchant;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.AuthorizationRepository;
import com.bankati.issuer.repository.CardRepository;
import com.bankati.issuer.repository.PaymentAuthenticationRepository;
import com.bankati.issuer.wallet.WalletStore;

/**
 * CFL-63 (idempotence, CFL-57) : une même demande reçue deux fois produit un seul débit et la même réponse.
 * Le dépôt des autorisations est simulé par une seule case : comme la contrainte UNIQUE sur transaction_id,
 * il ne garde qu'une autorisation par transaction.
 */
class AuthorizationIdempotenceTest {

    private static final String PAN = "9999013115803634";
    private static final UUID MERCHANT = UUID.randomUUID();

    private final CardCrypto crypto = new CardCrypto(new KeyProperties(key(), key(), key(), key()));
    private final AuthorizationRepository authorizations = mock(AuthorizationRepository.class);
    private final CardRepository cards = mock(CardRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final AtomicReference<Authorization> stored = new AtomicReference<>();

    private AuthorizationProcessor processor;
    private Account account;
    private Card card;

    @BeforeEach
    void setUp() {
        processor = new AuthorizationProcessor(authorizations, mock(PaymentAuthenticationRepository.class), cards,
                accounts, new CardVerifier(cards, crypto, mock(WalletStore.class)), crypto,
                new OtpProperties(Duration.ofMinutes(5), 3, Duration.ofMinutes(10)));

        when(authorizations.findByTransactionId(any())).thenAnswer(invocation -> Optional.ofNullable(stored.get())
                .filter(a -> a.getTransactionId().equals(invocation.getArgument(0))));
        when(authorizations.totalAcceptedSince(any(), any())).thenReturn(BigDecimal.ZERO.setScale(2));
        when(authorizations.save(any())).thenAnswer(invocation -> {
            stored.set(invocation.getArgument(0));
            return invocation.getArgument(0);
        });

        account = Account.open("MA0000000001", UUID.randomUUID(), "Porteur Test", new BigDecimal("1000.00"),
                UUID.randomUUID());
        when(accounts.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        UUID cardId = UUID.randomUUID();
        card = Card.issue(cardId, CardType.CLASSIQUE, account.getId(), crypto.encryptPan(PAN, cardId),
                crypto.fingerprint(PAN), CardNumbers.mask(PAN), YearMonth.now().plusYears(3),
                new BigDecimal("500.00"), new BigDecimal("2000.00"), UUID.randomUUID());
        when(cards.findByPanFingerprint(crypto.fingerprint(PAN))).thenReturn(Optional.of(card));
    }

    @Test
    void same_request_received_twice_reserves_once_and_gets_the_same_response() {
        AuthorizationRequest request = request(UUID.randomUUID(), 15_000L);

        AuthorizationResponse first = processor.decide(request);
        AuthorizationResponse second = processor.decide(request);

        assertThat(first.status()).isEqualTo(TransactionStatus.AUTORISEE);
        assertThat(second).isEqualTo(first);
        assertThat(account.getReserved()).isEqualByComparingTo("150.00");
        verify(authorizations, times(1)).save(any(Authorization.class));
    }

    @Test
    void same_transaction_with_a_different_amount_is_rejected() {
        UUID transactionId = UUID.randomUUID();
        processor.decide(request(transactionId, 15_000L));

        assertThatThrownBy(() -> processor.decide(request(transactionId, 90_000L)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).getCode())
                .isEqualTo("IDEMPOTENCY_CONFLICT");
        assertThat(account.getReserved()).isEqualByComparingTo("150.00");
    }

    @Test
    void duplicate_arriving_at_the_same_instant_gets_the_first_response() {
        AuthorizationProcessor racing = mock(AuthorizationProcessor.class);
        AuthorizationRequest request = request(UUID.randomUUID(), 15_000L);
        Authorization first = new Authorization(request.transactionId(), "hash", new BigDecimal("150.00"), "MAD",
                Channel.TERMINAL, MERCHANT, "Boutique", "MA", card);
        first.accept("123456");
        AuthorizationResponse firstResponse = AuthorizationResponse.of(first);
        // La contrainte UNIQUE refuse la deuxième insertion : le service renvoie la réponse déjà enregistrée.
        when(racing.decide(request)).thenThrow(new DataIntegrityViolationException("transaction_id déjà présent"));
        when(racing.replay(request)).thenReturn(firstResponse);

        AuthorizationResponse response = new AuthorizationService(racing).decide(request);

        assertThat(response).isEqualTo(firstResponse);
        verify(racing).replay(request);
    }

    private AuthorizationRequest request(UUID transactionId, long amountInCents) {
        return new AuthorizationRequest(transactionId, amountInCents, "MAD", Channel.TERMINAL,
                new Merchant(MERCHANT, "Boutique", "MA"),
                new CardPayment(PAN, card.getExpiry(), crypto.cvv(PAN, card.getExpiry())), Instant.now());
    }

    private static String key() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
