package com.bankati.issuer.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.AccountType;

import jakarta.persistence.LockModeType;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    /**
     * SELECT ... FOR UPDATE : un deuxième paiement sur le même compte attend la fin du premier.
     * Il lit donc toujours le solde à jour.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(UUID id);

    List<Account> findByOwnerIdAndTypeOrderByCreatedAt(UUID ownerId, AccountType type);
}
