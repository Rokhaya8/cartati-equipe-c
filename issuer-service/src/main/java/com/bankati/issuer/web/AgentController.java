package com.bankati.issuer.web;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.issuer.dto.AccountResponse;
import com.bankati.issuer.dto.CardResponse;
import com.bankati.issuer.dto.CashTopUpRequest;
import com.bankati.issuer.dto.IssueCardRequest;
import com.bankati.issuer.dto.OpenAccountRequest;
import com.bankati.issuer.dto.PrepaidCardRequest;
import com.bankati.issuer.service.AccountService;
import com.bankati.issuer.service.CardService;
import com.bankati.issuer.service.PrepaidService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Routes de l'agent de la banque.
 */
@RestController
@RequestMapping("/api/issuer/agent")
@PreAuthorize("hasRole('AGENT')")
@Tag(name = "Agent de la banque")
public class AgentController {

    private final AccountService accountService;
    private final CardService cardService;
    private final PrepaidService prepaidService;

    public AgentController(AccountService accountService, CardService cardService,
                           PrepaidService prepaidService) {
        this.accountService = accountService;
        this.cardService = cardService;
        this.prepaidService = prepaidService;
    }

    @PostMapping("/accounts")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Ouvrir un compte pour un client")
    public AccountResponse openAccount(@AuthenticationPrincipal Jwt agent, @Valid @RequestBody OpenAccountRequest request) {
        return accountService.open(request, UUID.fromString(agent.getSubject()), agent.getTokenValue());
    }

    @GetMapping("/accounts")
    @Operation(summary = "Comptes d'un client")
    public List<AccountResponse> accounts(@RequestParam UUID ownerId) {
        return accountService.findByOwner(ownerId);
    }

    @PostMapping("/cards")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Émettre une carte classique")
    public CardResponse issueCard(@AuthenticationPrincipal Jwt agent, @Valid @RequestBody IssueCardRequest request) {
        return cardService.issue(request, UUID.fromString(agent.getSubject()));
    }

    @GetMapping("/cards")
    @Operation(summary = "Cartes d'un client, numéros masqués")
    public List<CardResponse> cards(@RequestParam UUID ownerId) {
        return cardService.findByOwner(ownerId);
    }

    @PostMapping("/cards/{cardId}/oppose")
    @Operation(summary = "Mettre une carte en opposition (définitif)")
    public CardResponse oppose(@AuthenticationPrincipal Jwt agent, @PathVariable UUID cardId) {
        return cardService.opposeAsAgent(cardId, UUID.fromString(agent.getSubject()));
    }

    @PostMapping("/prepaid-cards")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Émettre une carte prépayée vide, anonyme ou vérifiée")
    public CardResponse issuePrepaid(@AuthenticationPrincipal Jwt agent, @Valid @RequestBody PrepaidCardRequest request) {
        return prepaidService.issue(request, UUID.fromString(agent.getSubject()), agent.getTokenValue());
    }

    @PostMapping("/prepaid-cards/{cardId}/top-ups")
    @Operation(summary = "Recharger en espèces. Peut être renvoyé sans danger")
    public CardResponse topUp(@AuthenticationPrincipal Jwt agent, @PathVariable UUID cardId,
                              @Valid @RequestBody CashTopUpRequest request) {
        return prepaidService.topUpInCash(cardId, request, UUID.fromString(agent.getSubject()));
    }

    @PostMapping("/prepaid-cards/{cardId}/verify")
    @Operation(summary = "Pièce d'identité contrôlée : le solde maximum augmente")
    public CardResponse verify(@AuthenticationPrincipal Jwt agent, @PathVariable UUID cardId) {
        return prepaidService.verifyIdentity(cardId, UUID.fromString(agent.getSubject()));
    }
}
