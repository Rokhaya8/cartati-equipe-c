package com.bankati.issuer.dto;

import java.util.UUID;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.Money;

/** Montants en centimes. */
public record AccountResponse(UUID id, String accountNumber, String holderName, long balance, long reserved,
                              long available) {

    public static AccountResponse of(Account account) {
        return new AccountResponse(account.getId(), account.getAccountNumber(), account.getHolderName(),
                Money.toCents(account.getBalance()), Money.toCents(account.getReserved()),
                Money.toCents(account.available()));
    }
}
