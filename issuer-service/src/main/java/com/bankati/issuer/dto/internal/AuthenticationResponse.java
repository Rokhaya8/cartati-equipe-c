package com.bankati.issuer.dto.internal;

import java.time.Instant;
import java.util.UUID;

import com.bankati.issuer.domain.AuthenticationStatus;
import com.bankati.issuer.domain.PaymentAuthentication;
import com.bankati.issuer.domain.RefusalCode;

public record AuthenticationResponse(
        UUID transactionId,
        String status,
        UUID authenticationId,
        Instant expiresAt,
        String maskedPan,
        RefusalCode refusalCode
) {
    public static AuthenticationResponse of(PaymentAuthentication authentication) {
        if (authentication.getStatus() == AuthenticationStatus.REFUSEE) {
            return new AuthenticationResponse(authentication.getTransactionId(), "REFUSEE", null, null, null,
                    authentication.getRefusalCode());
        }
        return new AuthenticationResponse(authentication.getTransactionId(), "OTP_REQUIS", authentication.getId(),
                authentication.getExpiresAt(), authentication.getMaskedPan(), null);
    }
}
