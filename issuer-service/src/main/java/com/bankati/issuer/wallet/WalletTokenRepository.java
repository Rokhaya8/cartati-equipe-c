package com.bankati.issuer.wallet;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface WalletTokenRepository extends JpaRepository<WalletToken, String> {

    Optional<WalletToken> findByCardIdAndRemovedAtIsNull(UUID cardId);

    boolean existsByCardIdAndRemovedAtIsNull(UUID cardId);

    @Query("""
            select w.token from WalletToken w
            where w.removedAt is not null and w.erasedAt is null and w.nextAttemptAt <= :now
            order by w.nextAttemptAt
            """)
    List<String> findToErase(Instant now, Limit limit);
}
