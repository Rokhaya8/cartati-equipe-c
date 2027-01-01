package com.bankati.issuer.clearing;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ReconciliationGapRepository extends JpaRepository<ReconciliationGap, Long> {

    List<ReconciliationGap> findByFileIdInOrderById(Collection<UUID> fileIds);

    @Modifying
    @Query("delete from ReconciliationGap g where g.fileId = :fileId")
    void deleteByFile(UUID fileId);
}
