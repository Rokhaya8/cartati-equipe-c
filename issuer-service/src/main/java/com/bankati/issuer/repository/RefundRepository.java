package com.bankati.issuer.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bankati.issuer.domain.Refund;

public interface RefundRepository extends JpaRepository<Refund, UUID> {

    List<Refund> findByClearingDate(LocalDate clearingDate);
}
