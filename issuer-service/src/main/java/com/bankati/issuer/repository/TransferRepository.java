package com.bankati.issuer.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.bankati.issuer.domain.Transfer;

public interface TransferRepository extends JpaRepository<Transfer, UUID> {

    @Query("""
            select t from Transfer t, Card c, Account a
            where t.cardId = c.id and c.accountId = a.id and a.ownerId = :ownerId
            order by t.createdAt desc
            """)
    List<Transfer> findByOwner(UUID ownerId, Limit limit);
}
