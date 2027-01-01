package com.bankati.issuer.web;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.issuer.dto.AccountResponse;
import com.bankati.issuer.dto.CardLimitsRequest;
import com.bankati.issuer.dto.CardResponse;
import com.bankati.issuer.dto.CardSecrets;
import com.bankati.issuer.dto.ClosePrepaidRequest;
import com.bankati.issuer.dto.OperationResponse;
import com.bankati.issuer.dto.TopUpRequest;
import com.bankati.issuer.dto.TransferResponse;
import com.bankati.issuer.dto.VirtualCardRequest;
import com.bankati.issuer.phone.SimulatedPhone;
import com.bankati.issuer.service.AccountService;
import com.bankati.issuer.service.CardService;
import com.bankati.issuer.service.PrepaidService;
import com.bankati.issuer.service.VirtualCardService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Application du porteur. L'identité vient toujours du jeton, jamais d'un paramètre :
 * un client ne peut pas demander les données d'un autre.
 */
@RestController
@RequestMapping("/api/issuer/me")
@PreAuthorize("hasRole('CLIENT')")
@Tag(name = "Porteur de carte")
public class HolderController {

    private final AccountService accountService;
    private final CardService cardService;
    private final PrepaidService prepaidService;
    private final VirtualCardService virtualCardService;
    private final SimulatedPhone phone;

    public HolderController(AccountService accountService, CardService cardService, PrepaidService prepaidService,
                            VirtualCardService virtualCardService, SimulatedPhone phone) {
        this.accountService = accountService;
        this.cardService = cardService;
        this.prepaidService = prepaidService;
        this.virtualCardService = virtualCardService;
        this.phone = phone;
    }

    @GetMapping("/accounts")
    @Operation(summary = "Mes comptes et mes soldes")
    public List<AccountResponse> accounts(@AuthenticationPrincipal Jwt client) {
        return accountService.findByOwner(id(client));
    }

    @GetMapping("/operations")
    @Operation(summary = "Mes opérations, 20 par page")
    public Page<OperationResponse> operations(@AuthenticationPrincipal Jwt client,
                                              @RequestParam(defaultValue = "0") int page) {
        return accountService.operations(id(client), Math.max(0, page));
    }

    @GetMapping("/cards")
    @Operation(summary = "Mes cartes, numéros masqués")
    public List<CardResponse> cards(@AuthenticationPrincipal Jwt client) {
        return cardService.findByOwner(id(client));
    }

    @PostMapping("/cards/{cardId}/reveal")
    @Operation(summary = "Afficher le numéro complet et le CVV de ma carte")
    public ResponseEntity<CardSecrets> reveal(@AuthenticationPrincipal Jwt client, @PathVariable UUID cardId) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cardService.reveal(cardId, id(client)));
    }

    @PostMapping("/cards/{cardId}/block")
    @Operation(summary = "Bloquer ma carte (réversible)")
    public CardResponse block(@AuthenticationPrincipal Jwt client, @PathVariable UUID cardId) {
        return cardService.block(cardId, id(client));
    }

    @PostMapping("/cards/{cardId}/unblock")
    @Operation(summary = "Débloquer ma carte")
    public CardResponse unblock(@AuthenticationPrincipal Jwt client, @PathVariable UUID cardId) {
        return cardService.unblock(cardId, id(client));
    }

    @PostMapping("/cards/{cardId}/oppose")
    @Operation(summary = "Faire opposition : carte perdue ou volée (définitif)")
    public CardResponse oppose(@AuthenticationPrincipal Jwt client, @PathVariable UUID cardId) {
        return cardService.opposeAsOwner(cardId, id(client));
    }

    @PutMapping("/cards/{cardId}/limits")
    @Operation(summary = "Changer mes plafonds, dans la limite fixée par la banque")
    public CardResponse changeLimits(@AuthenticationPrincipal Jwt client, @PathVariable UUID cardId,
                                     @Valid @RequestBody CardLimitsRequest request) {
        return cardService.changeLimits(cardId, id(client), request);
    }

    @PostMapping("/prepaid-cards/{cardId}/top-ups")
    @Operation(summary = "Recharger ma carte prépayée depuis mon compte. Peut être renvoyé sans danger")
    public CardResponse topUp(@AuthenticationPrincipal Jwt client, @PathVariable UUID cardId,
                              @Valid @RequestBody TopUpRequest request) {
        return prepaidService.topUp(cardId, request, id(client));
    }

    @PostMapping("/prepaid-cards/{cardId}/close")
    @Operation(summary = "Clôturer ma carte prépayée et récupérer son solde (définitif)")
    public CardResponse closePrepaid(@AuthenticationPrincipal Jwt client, @PathVariable UUID cardId,
                                     @Valid @RequestBody ClosePrepaidRequest request) {
        return prepaidService.close(cardId, request, id(client));
    }

    @GetMapping("/transfers")
    @Operation(summary = "Mes 20 dernières recharges et clôtures")
    public List<TransferResponse> transfers(@AuthenticationPrincipal Jwt client) {
        return prepaidService.transfers(id(client));
    }

    @PostMapping("/virtual-cards")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Créer une carte virtuelle temporaire")
    public CardResponse createVirtual(@AuthenticationPrincipal Jwt client,
                                      @Valid @RequestBody VirtualCardRequest request) {
        return virtualCardService.create(request, id(client));
    }

    @PostMapping("/virtual-cards/{cardId}/close")
    @Operation(summary = "Supprimer ma carte virtuelle (définitif)")
    public CardResponse closeVirtual(@AuthenticationPrincipal Jwt client, @PathVariable UUID cardId) {
        return virtualCardService.close(cardId, id(client));
    }

    @GetMapping("/sms")
    @Operation(summary = "Téléphone simulé : mes derniers SMS")
    public List<SimulatedPhone.Sms> sms(@AuthenticationPrincipal Jwt client) {
        return phone.read(id(client));
    }

    private static UUID id(Jwt client) {
        return UUID.fromString(client.getSubject());
    }
}
