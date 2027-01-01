package com.bankati.issuer.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;

/** @param accountId compte bancaire qui reçoit le solde, puis les remboursements arrivés plus tard */
public record ClosePrepaidRequest(@NotNull UUID accountId) {
}
