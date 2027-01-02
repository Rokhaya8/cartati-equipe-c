package com.bankati.issuer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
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

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bankati.issuer.crypto.CardCrypto;
import com.bankati.issuer.crypto.CardNumbers;
import com.bankati.issuer.crypto.KeyProperties;
import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.Authorization;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.CardType;
import com.bankati.issuer.domain.Channel;
import com.bankati.issuer.dto.internal.AuthorizationRequest;
import com.bankati.issuer.dto.internal.CardPayment;
import com.bankati.issuer.dto.internal.Merchant;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.AuthorizationRepository;
import com.bankati.issuer.repository.CardRepository;
import com.bankati.issuer.repository.PaymentAuthenticationRepository;
import com.bankati.issuer.wallet.WalletStore;

import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/**
 * Métrique lue par Grafana : chaque décision est comptée une fois, avec son statut et son code de refus.
 * Une réponse rejouée (même demande reçue deux fois) n'est pas comptée une deuxième fois.
 */
class AuthorizationMetricsTest {

    private static final String PAN = "9999013115803634";
    private static final UUID MERCHANT = UUID.randomUUID();

    private final SimpleMeterRegistry registry = new SimpleMeterRegistry();
    private final CardCrypto crypto = new CardCrypto(new KeyProperties(key(), key(), key(), key()));
    private final AuthorizationRepository authorizations = mock(AuthorizationRepository.class);
    private final CardRepository cards = mock(CardRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final AtomicReference<Authorization> stored = new AtomicReference<>();

    private AuthorizationProcessor processor;
    private Card card;

    @BeforeEach
    void setUp() {
        Metrics.addRegistry(registry);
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

        Account account = Account.open("MA0000000001", UUID.randomUUID(), "Porteur Test", new BigDecimal("100.00"),
                UUID.randomUUID());
        when(accounts.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        UUID cardId = UUID.randomUUID();
        card = Card.issue(cardId, CardType.CLASSIQUE, account.getId(), crypto.encryptPan(PAN, cardId),
                crypto.fingerprint(PAN), CardNumbers.mask(PAN), YearMonth.now().plusYears(3),
                new BigDecimal("500.00"), new BigDecimal("2000.00"), UUID.randomUUID());
        when(cards.findByPanFingerprint(crypto.fingerprint(PAN))).thenReturn(Optional.of(card));
    }

    @AfterEach
    void removeRegistry() {
        Metrics.removeRegistry(registry);
    }

    @Test
    void accepted_and_refused_payments_are_counted_with_their_code() {
        processor.decide(request(5_000L));    // 50 DH sur 100 DH : accepté
        processor.decide(request(20_000L));   // 200 DH : sous le plafond, mais solde insuffisant

        assertThat(count("AUTORISEE", "AUCUN")).isEqualTo(1.0);
        assertThat(count("REFUSEE", "SOLDE_INSUFFISANT")).isEqualTo(1.0);
    }

    @Test
    void replayed_request_is_not_counted_twice() {
        AuthorizationRequest request = request(5_000L);

        processor.decide(request);
        processor.decide(request);

        assertThat(count("AUTORISEE", "AUCUN")).isEqualTo(1.0);
    }

    private double count(String status, String refusal) {
        var counter = registry.find(AuthorizationProcessor.AUTHORIZATIONS_METRIC)
                .tag("status", status).tag("refusal", refusal).counter();
        return counter == null ? 0.0 : counter.count();
    }

    private AuthorizationRequest request(long amountInCents) {
        return new AuthorizationRequest(UUID.randomUUID(), amountInCents, "MAD", Channel.TERMINAL,
                new Merchant(MERCHANT, "Boutique", "MA"),
                new CardPayment(PAN, card.getExpiry(), crypto.cvv(PAN, card.getExpiry())), Instant.now());
    }

    private static String key() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
