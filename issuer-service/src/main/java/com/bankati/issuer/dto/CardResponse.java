package com.bankati.issuer.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.YearMonth;
import java.util.UUID;

import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.Card;
import com.bankati.issuer.domain.CardStatus;
import com.bankati.issuer.domain.CardType;
import com.bankati.issuer.domain.Money;
import com.bankati.issuer.domain.VerificationLevel;

/** Montants en centimes. prepaid et virtual ne sont remplis que pour ces types de carte. walletToken : fin du jeton
 * de la carte dans un téléphone, absent si elle n'y est pas. */
public record CardResponse(UUID id, UUID accountId, CardType type, String maskedPan, YearMonth expiry,
                           CardStatus status, long dailyLimit, long monthlyLimit, String walletToken,
                           Prepaid prepaid, Virtual virtual) {

    public static CardResponse of(Card card, String walletToken, Prepaid prepaid, Virtual virtual) {
        return new CardResponse(card.getId(), card.getAccountId(), card.getType(), card.getMaskedPan(),
                card.getExpiry(), card.getStatus(), Money.toCents(card.getDailyLimit()),
                Money.toCents(card.getMonthlyLimit()), walletToken, prepaid, virtual);
    }

    public record Prepaid(VerificationLevel level, long balance, long reserved, long available, long maxBalance) {

        public static Prepaid of(Account account, BigDecimal maxBalance) {
            return new Prepaid(account.getVerificationLevel(), Money.toCents(account.getBalance()),
                    Money.toCents(account.getReserved()), Money.toCents(account.available()),
                    Money.toCents(maxBalance));
        }
    }

    /** @param finished plus aucun paiement possible : expirée, déjà utilisée ou supprimée */
    public record Virtual(long maxAmount, long spent, Instant expiresAt, boolean singleUse, boolean singleMerchant,
                          boolean finished) {

        public static Virtual of(Card card, BigDecimal spent) {
            boolean finished = card.getStatus() == CardStatus.CLOTUREE || card.getStatus() == CardStatus.OPPOSEE
                    || !Instant.now().isBefore(card.getExpiresAt()) || card.isSingleUse() && spent.signum() > 0;
            return new Virtual(Money.toCents(card.getMaxAmount()), Money.toCents(spent), card.getExpiresAt(),
                    card.isSingleUse(), card.isSingleMerchant(), finished);
        }
    }
}
