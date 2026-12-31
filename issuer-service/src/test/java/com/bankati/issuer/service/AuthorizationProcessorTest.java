package com.bankati.issuer.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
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
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.CardType;
import com.bankati.issuer.domain.Channel;
import com.bankati.issuer.domain.PaymentAuthentication;
import com.bankati.issuer.domain.RefusalCode;
import com.bankati.issuer.domain.TransactionStatus;
import com.bankati.issuer.dto.internal.AuthenticatedPayment;
import com.bankati.issuer.dto.internal.AuthorizationRequest;
import com.bankati.issuer.dto.internal.AuthorizationResponse;
import com.bankati.issuer.dto.internal.CardPayment;
import com.bankati.issuer.dto.internal.Merchant;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.AuthorizationRepository;
import com.bankati.issuer.repository.CardRepository;
import com.bankati.issuer.repository.PaymentAuthenticationRepository;
import com.bankati.issuer.wallet.WalletStore;

/**
 * CFL-30 : un test par cas de la décision d'autorisation (autorisé, solde insuffisant, carte bloquée,
 * carte expirée, plafond dépassé, OTP invalide). Les dépôts sont simulés, la vérification de la carte
 * et le chiffrement sont les vrais.
 */
class AuthorizationProcessorTest {

    private static final String PAN = "9999013115803634";
    // La carte compare son expiration au mois UTC : le test fait de même, sinon il échoue
    // la nuit d'un changement de mois quand le fuseau de la machine n'est pas UTC.
    private static final YearMonth THIS_MONTH = YearMonth.now(ZoneOffset.UTC);
    private static final YearMonth VALID_EXPIRY = THIS_MONTH.plusYears(3);
    private static final UUID MERCHANT = UUID.randomUUID();

    private final CardCrypto crypto = new CardCrypto(new KeyProperties(key(), key(), key(), key()));
    private final AuthorizationRepository authorizations = mock(AuthorizationRepository.class);
    private final PaymentAuthenticationRepository authentications = mock(PaymentAuthenticationRepository.class);
    private final CardRepository cards = mock(CardRepository.class);
    private final AccountRepository accounts = mock(AccountRepository.class);
    private final WalletStore wallets = mock(WalletStore.class);

    private AuthorizationProcessor processor;

    @BeforeEach
    void setUp() {
        CardVerifier verifier = new CardVerifier(cards, crypto, wallets);
        OtpProperties otp = new OtpProperties(Duration.ofMinutes(5), 3, Duration.ofMinutes(10));
        processor = new AuthorizationProcessor(authorizations, authentications, cards, accounts, verifier, crypto, otp);

        when(authorizations.findByTransactionId(any())).thenReturn(Optional.empty());
        when(authorizations.totalAcceptedSince(any(), any())).thenReturn(BigDecimal.ZERO.setScale(2));
        when(authorizations.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void payment_within_balance_and_limits_is_authorized() {
        Account account = account("1000.00");
        Card card = card(account, VALID_EXPIRY, "500.00", "2000.00");

        AuthorizationResponse response = processor.decide(cardPayment(card, 15_000L));

        assertThat(response.status()).isEqualTo(TransactionStatus.AUTORISEE);
        assertThat(response.refusalCode()).isNull();
        assertThat(response.authorizationCode()).hasSize(6);
        assertThat(response.maskedPan()).doesNotContain(PAN);
        assertThat(account.getReserved()).isEqualByComparingTo("150.00");
    }

    @Test
    void payment_above_available_balance_is_refused_with_insufficient_funds() {
        Account account = account("100.00");
        Card card = card(account, VALID_EXPIRY, "500.00", "2000.00");

        AuthorizationResponse response = processor.decide(cardPayment(card, 15_000L));

        assertRefused(response, RefusalCode.SOLDE_INSUFFISANT);
        assertThat(account.getReserved()).isEqualByComparingTo("0.00");
    }

    @Test
    void blocked_card_is_refused() {
        Account account = account("1000.00");
        Card card = card(account, VALID_EXPIRY, "500.00", "2000.00");
        card.block();

        AuthorizationResponse response = processor.decide(cardPayment(card, 15_000L));

        assertRefused(response, RefusalCode.CARTE_BLOQUEE);
        verify(accounts, never()).findByIdForUpdate(any());
    }

    @Test
    void expired_card_is_refused() {
        Account account = account("1000.00");
        Card card = card(account, THIS_MONTH.minusMonths(1), "500.00", "2000.00");

        AuthorizationResponse response = processor.decide(cardPayment(card, 15_000L));

        assertRefused(response, RefusalCode.CARTE_EXPIREE);
        verify(accounts, never()).findByIdForUpdate(any());
    }

    @Test
    void payment_above_daily_limit_is_refused() {
        Account account = account("10000.00");
        Card card = card(account, VALID_EXPIRY, "500.00", "2000.00");
        // 450 MAD déjà autorisés aujourd'hui : 100 MAD de plus dépassent le plafond journalier de 500 MAD.
        when(authorizations.totalAcceptedSince(any(), any())).thenReturn(new BigDecimal("450.00"));

        AuthorizationResponse response = processor.decide(cardPayment(card, 10_000L));

        assertRefused(response, RefusalCode.PLAFOND_DEPASSE);
        assertThat(account.getReserved()).isEqualByComparingTo("0.00");
    }

    @Test
    void online_payment_with_unknown_authentication_is_refused_with_invalid_otp() {
        UUID unknown = UUID.randomUUID();
        when(authentications.findByIdForUpdate(unknown)).thenReturn(Optional.empty());

        AuthorizationResponse response = processor.decide(request(new AuthenticatedPayment(unknown), 15_000L));

        assertRefused(response, RefusalCode.OTP_INVALIDE);
        verify(accounts, never()).findByIdForUpdate(any());
    }

    @Test
    void online_payment_whose_code_was_not_validated_is_refused_with_invalid_otp() {
        Account account = account("1000.00");
        Card card = card(account, VALID_EXPIRY, "500.00", "2000.00");
        UUID authenticationId = UUID.randomUUID();
        AuthorizationRequest request = request(new AuthenticatedPayment(authenticationId), 15_000L);
        // Le code a été envoyé mais jamais validé par le porteur.
        PaymentAuthentication pending = PaymentAuthentication.otpSent(authenticationId, request.transactionId(), "hash",
                new BigDecimal("150.00"), MERCHANT, "Boutique", card, "otp-hash", Duration.ofMinutes(5));
        when(authentications.findByIdForUpdate(authenticationId)).thenReturn(Optional.of(pending));
        when(cards.findById(card.getId())).thenReturn(Optional.of(card));

        AuthorizationResponse response = processor.decide(request);

        assertRefused(response, RefusalCode.OTP_INVALIDE);
        assertThat(account.getReserved()).isEqualByComparingTo("0.00");
    }

    private void assertRefused(AuthorizationResponse response, RefusalCode code) {
        assertThat(response.status()).isEqualTo(TransactionStatus.REFUSEE);
        assertThat(response.refusalCode()).isEqualTo(code);
        assertThat(response.authorizationCode()).isNull();
        verify(authorizations).save(any(Authorization.class));
    }

    private Account account(String balance) {
        Account account = Account.open("MA0000000001", UUID.randomUUID(), "Porteur Test", new BigDecimal(balance),
                UUID.randomUUID());
        when(accounts.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
        return account;
    }

    private Card card(Account account, YearMonth expiry, String dailyLimit, String monthlyLimit) {
        UUID id = UUID.randomUUID();
        Card card = Card.issue(id, CardType.CLASSIQUE, account.getId(), crypto.encryptPan(PAN, id),
                crypto.fingerprint(PAN), CardNumbers.mask(PAN), expiry, new BigDecimal(dailyLimit),
                new BigDecimal(monthlyLimit), UUID.randomUUID());
        when(cards.findByPanFingerprint(crypto.fingerprint(PAN))).thenReturn(Optional.of(card));
        return card;
    }

    private AuthorizationRequest cardPayment(Card card, long amountInCents) {
        return request(new CardPayment(PAN, card.getExpiry(), crypto.cvv(PAN, card.getExpiry())), amountInCents);
    }

    private static AuthorizationRequest request(com.bankati.issuer.dto.internal.PaymentMethod payment,
                                                long amountInCents) {
        return new AuthorizationRequest(UUID.randomUUID(), amountInCents, "MAD", Channel.EN_LIGNE,
                new Merchant(MERCHANT, "Boutique", "MA"), payment, Instant.now());
    }

    private static String key() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
