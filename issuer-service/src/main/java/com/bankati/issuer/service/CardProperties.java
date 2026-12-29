package com.bankati.issuer.service;

import java.math.BigDecimal;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.bankati.issuer.domain.VerificationLevel;

@ConfigurationProperties("bankati.cards")
public record CardProperties(int validityYears, BigDecimal defaultDailyLimit, BigDecimal defaultMonthlyLimit,
                             BigDecimal maxDailyLimit, BigDecimal maxMonthlyLimit, String binClassic, Prepaid prepaid,
                             Virtual virtual) {

    /** Solde maximum selon le niveau d'identification. */
    public record Prepaid(String bin, BigDecimal maxBalanceAnonymous, BigDecimal maxBalanceVerified) {

        public BigDecimal maxBalance(VerificationLevel level) {
            return level == VerificationLevel.VERIFIEE ? maxBalanceVerified : maxBalanceAnonymous;
        }
    }

    public record Virtual(String bin, BigDecimal maxAmount, int maxLive) {
    }
}
