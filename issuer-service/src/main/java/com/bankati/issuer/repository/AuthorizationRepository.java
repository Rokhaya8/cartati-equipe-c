package com.bankati.issuer.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.bankati.issuer.domain.Authorization;

import jakarta.persistence.LockModeType;

public interface AuthorizationRepository extends JpaRepository<Authorization, UUID> {

    Optional<Authorization> findByTransactionId(UUID transactionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Authorization a where a.transactionId = :transactionId")
    Optional<Authorization> findByTransactionIdForUpdate(UUID transactionId);

    /** Total déjà accepté avec cette carte depuis une date. Les refus et annulations ne comptent pas. */
    @Query("""
            select coalesce(sum(a.amount), 0) from Authorization a
            where a.cardId = :cardId and a.decidedAt >= :since
              and a.status in (com.bankati.issuer.domain.TransactionStatus.AUTORISEE,
                               com.bankati.issuer.domain.TransactionStatus.CAPTUREE,
                               com.bankati.issuer.domain.TransactionStatus.REMBOURSEE)
            """)
    BigDecimal totalAcceptedSince(UUID cardId, Instant since);

    /** Commerçants déjà payés avec cette carte. Un paiement annulé ne compte pas. */
    @Query("""
            select distinct a.merchantId from Authorization a
            where a.cardId = :cardId
              and a.status in (com.bankati.issuer.domain.TransactionStatus.AUTORISEE,
                               com.bankati.issuer.domain.TransactionStatus.CAPTUREE,
                               com.bankati.issuer.domain.TransactionStatus.REMBOURSEE)
            """)
    List<UUID> findPaidMerchants(UUID cardId);

    @Query("""
            select o from Authorization o, Account a
            where o.accountId = a.id and a.ownerId = :ownerId
            order by o.decidedAt desc
            """)
    Page<Authorization> findByOwner(UUID ownerId, Pageable pageable);

    List<Authorization> findByClearingDate(LocalDate clearingDate);

    List<Authorization> findByTransactionIdIn(Collection<UUID> transactionIds);
}
