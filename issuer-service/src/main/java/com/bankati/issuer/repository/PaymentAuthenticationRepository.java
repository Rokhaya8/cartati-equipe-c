package com.bankati.issuer.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.bankati.issuer.domain.PaymentAuthentication;

import jakarta.persistence.LockModeType;

public interface PaymentAuthenticationRepository extends JpaRepository<PaymentAuthentication, UUID> {

    Optional<PaymentAuthentication> findByTransactionId(UUID transactionId);

    /** Verrou : des essais de code envoyés en même temps sont comptés un par un. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PaymentAuthentication p where p.id = :id")
    Optional<PaymentAuthentication> findByIdForUpdate(UUID id);
}
