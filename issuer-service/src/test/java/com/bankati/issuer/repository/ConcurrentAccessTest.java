package com.bankati.issuer.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.Authorization;
import com.bankati.issuer.domain.CancellationReason;

/**
 * CFL-63 (accès simultanés, CFL-58 ; doublons, CFL-57) : ces garanties reposent sur PostgreSQL
 * (verrou SELECT ... FOR UPDATE, contrainte UNIQUE). Le test démarre donc une vraie base avec Testcontainers,
 * y applique les migrations Flyway, et lance les demandes depuis plusieurs threads en même temps.
 * Docker doit tourner sur la machine (il est disponible sur les machines GitHub Actions).
 */
@DataJpaTest(properties = {
        // IssuerServiceApplication lit toutes les @ConfigurationProperties : KeyProperties exige des clés valides.
        "bankati.keys.card-encryption=" + ConcurrentAccessTest.TEST_KEY,
        "bankati.keys.card-fingerprint=" + ConcurrentAccessTest.TEST_KEY,
        "bankati.keys.card-cvv=" + ConcurrentAccessTest.TEST_KEY,
        "bankati.keys.otp=" + ConcurrentAccessTest.TEST_KEY
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Testcontainers
// Chaque thread a sa propre transaction, validée pour de vrai : pas de transaction de test englobante.
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ConcurrentAccessTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    /** 32 octets à zéro en base64 : une clé de test, jamais utilisée hors de ce test. */
    static final String TEST_KEY = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=";

    private static final int THREADS = 10;

    @Autowired
    private AccountRepository accounts;

    @Autowired
    private AuthorizationRepository authorizations;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final ExecutorService pool = Executors.newFixedThreadPool(THREADS);

    @AfterEach
    void stopThreads() {
        pool.shutdownNow();
    }

    @Test
    void simultaneous_payments_never_reserve_more_than_the_balance() throws Exception {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        Account saved = transaction.execute(status -> accounts.save(Account.open(accountNumber(), UUID.randomUUID(),
                "Porteur Test", new BigDecimal("100.00"), UUID.randomUUID())));
        UUID accountId = saved.getId();
        BigDecimal amount = new BigDecimal("20.00");

        // 10 paiements de 20 DH partent en même temps sur un compte de 100 DH : seuls 5 peuvent passer.
        List<Boolean> results = runTogether(() -> transaction.execute(status -> {
            Account account = accounts.findByIdForUpdate(accountId).orElseThrow();
            if (!account.canReserve(amount)) {
                return false;
            }
            account.reserve(amount);
            return true;
        }));

        assertThat(results).filteredOn(Boolean::booleanValue).hasSize(5);
        Account after = accounts.findById(accountId).orElseThrow();
        assertThat(after.getReserved()).isEqualByComparingTo("100.00");
        assertThat(after.available()).isEqualByComparingTo("0.00");
    }

    @Test
    void same_transaction_received_simultaneously_is_recorded_only_once() throws Exception {
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        UUID transactionId = UUID.randomUUID();

        // 10 messages avec le même identifiant arrivent en même temps : la contrainte UNIQUE n'en garde qu'un.
        List<Boolean> results = runTogether(() -> {
            try {
                transaction.executeWithoutResult(status -> authorizations.saveAndFlush(
                        Authorization.cancelledBeforeRequest(transactionId, CancellationReason.TIMEOUT)));
                return true;
            } catch (DataIntegrityViolationException duplicate) {
                return false;
            }
        });

        assertThat(results).filteredOn(Boolean::booleanValue).hasSize(1);
        assertThat(authorizations.findByTransactionId(transactionId)).isPresent();
    }

    /** Lance la même action depuis tous les threads au même signal, et attend tous les résultats. */
    private List<Boolean> runTogether(Callable<Boolean> action) throws InterruptedException, ExecutionException {
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Boolean>> futures = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return action.call();
            }));
        }
        start.countDown();
        List<Boolean> results = new ArrayList<>();
        for (Future<Boolean> future : futures) {
            try {
                results.add(future.get(30, TimeUnit.SECONDS));
            } catch (java.util.concurrent.TimeoutException e) {
                throw new AssertionError("Une demande est restée bloquée plus de 30 secondes", e);
            }
        }
        return results;
    }

    private static String accountNumber() {
        return "MA" + String.format("%010d", Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 10_000_000_000L));
    }
}
