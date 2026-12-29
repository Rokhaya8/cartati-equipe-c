package com.bankati.issuer.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import com.bankati.issuer.domain.Card;

import jakarta.persistence.LockModeType;

public interface CardRepository extends JpaRepository<Card, UUID> {

    Optional<Card> findByPanFingerprint(String panFingerprint);

    @Query("""
            select c from Card c, Account a
            where c.accountId = a.id and a.ownerId = :ownerId
            order by c.createdAt
            """)
    List<Card> findByOwner(UUID ownerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Card c where c.id = :id")
    Optional<Card> findByIdForUpdate(UUID id);

    @Query("""
            select count(c) from Card c
            where c.accountId = :accountId and c.type = com.bankati.issuer.domain.CardType.VIRTUELLE
              and c.status <> com.bankati.issuer.domain.CardStatus.CLOTUREE and c.expiresAt > :now
            """)
    long countLiveVirtual(UUID accountId, Instant now);

    /** Le propriétaire fait partie de la recherche : la carte d'un autre client est « introuvable ». */
    @Query("select c from Card c, Account a where c.accountId = a.id and c.id = :id and a.ownerId = :ownerId")
    Optional<Card> findByIdAndOwner(UUID id, UUID ownerId);
}
