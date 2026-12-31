package com.bankati.issuer.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.bankati.issuer.domain.Authorization;
import com.bankati.issuer.dto.internal.CancellationRequest;
import com.bankati.issuer.dto.internal.CancellationResponse;
import com.bankati.issuer.exception.BusinessException;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.AuthorizationRepository;

@Component
public class CancellationProcessor {

    private static final Logger log = LoggerFactory.getLogger(CancellationProcessor.class);

    private final AuthorizationRepository authorizations;
    private final AccountRepository accounts;

    public CancellationProcessor(AuthorizationRepository authorizations, AccountRepository accounts) {
        this.authorizations = authorizations;
        this.accounts = accounts;
    }

    /** Le verrou sur la ligne garantit que deux annulations simultanées ne libèrent l'argent qu'une fois. */
    @Transactional
    public CancellationResponse cancel(CancellationRequest request) {
        Authorization authorization = authorizations.findByTransactionIdForUpdate(request.transactionId()).orElse(null);
        if (authorization == null) {
            log.info("Annulation reçue avant la demande : identifiant mémorisé, motif={}", request.reason());
            return CancellationResponse.of(authorizations.save(
                    Authorization.cancelledBeforeRequest(request.transactionId(), request.reason())));
        }
        switch (authorization.getStatus()) {
            case AUTORISEE -> {
                accounts.findByIdForUpdate(authorization.getAccountId()).orElseThrow()
                        .release(authorization.getAmount());
                authorization.cancel(request.reason());
                log.info("Paiement annulé, {} DH libérés, motif={}", authorization.getAmount(), request.reason());
            }
            case REFUSEE, ANNULEE -> log.info("Annulation sans effet : paiement déjà {}", authorization.getStatus());
            default -> throw BusinessException.conflict("INVALID_TRANSITION",
                    "Paiement déjà débité : il faut le rembourser");
        }
        return CancellationResponse.of(authorization);
    }
}
