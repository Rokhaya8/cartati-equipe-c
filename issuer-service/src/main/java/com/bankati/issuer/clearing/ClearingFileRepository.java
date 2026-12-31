package com.bankati.issuer.clearing;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;

public interface ClearingFileRepository extends JpaRepository<ClearingFile, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from ClearingFile f where f.id = :id")
    Optional<ClearingFile> findByIdForUpdate(UUID id);

    @Query("""
            select f.id from ClearingFile f
            where f.status = com.bankati.issuer.clearing.ClearingFileStatus.A_IMPORTER and f.nextAttemptAt <= :now
            order by f.nextAttemptAt
            """)
    List<UUID> findDue(Instant now, Limit limit);

    List<ClearingFile> findByOrderByClearingDateDescAnnouncedAtDesc(Limit limit);
}
