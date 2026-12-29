package com.bankati.issuer.dto;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.AuthenticationStatus;
import com.bankati.issuer.domain.Money;
import com.bankati.issuer.domain.PaymentAuthentication;

/** Ce que la page de la banque affiche au client pendant la saisie du code. */
public record OtpView(UUID transactionId, String merchantName, long amount, String maskedPan,
                      AuthenticationStatus status, int remainingAttempts, Instant expiresAt) {

    public static OtpView of(PaymentAuthentication a, int maxAttempts) {
        return new OtpView(a.getTransactionId(), a.getMerchantName(), Money.toCents(a.getAmount()), a.getMaskedPan(),
                a.getStatus(), Math.max(0, maxAttempts - a.getAttempts()), a.getExpiresAt());
    }
}
