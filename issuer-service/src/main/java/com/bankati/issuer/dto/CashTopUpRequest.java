package com.bankati.issuer.dto;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Recharge en espèces, au guichet. */
public record CashTopUpRequest(@NotNull UUID topUpId, @NotNull @Min(100) @Max(100_000_000) Long amount) {
}
