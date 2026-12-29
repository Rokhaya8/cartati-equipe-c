package com.bankati.issuer.dto.internal;

import com.fasterxml.jackson.annotation.JsonSubTypes;
import com.fasterxml.jackson.annotation.JsonTypeInfo;

/** Le champ type du message indique la forme reçue. */
@JsonTypeInfo(use = JsonTypeInfo.Id.NAME, property = "type")
@JsonSubTypes({
        @JsonSubTypes.Type(value = CardPayment.class, name = "CARTE"),
        @JsonSubTypes.Type(value = AuthenticatedPayment.class, name = "AUTHENTIFICATION"),
        @JsonSubTypes.Type(value = ResolvedWalletPayment.class, name = "PORTEFEUILLE")
})
public sealed interface PaymentMethod permits CardPayment, AuthenticatedPayment, ResolvedWalletPayment {
}
