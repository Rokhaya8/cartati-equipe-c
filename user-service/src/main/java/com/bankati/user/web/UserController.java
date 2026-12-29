package com.bankati.user.web;

import java.net.URI;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bankati.user.domain.Role;
import com.bankati.user.dto.CreateUserRequest;
import com.bankati.user.dto.CreatedUserResponse;
import com.bankati.user.dto.UserResponse;
import com.bankati.user.dto.UserSearchRequest;
import com.bankati.user.security.AuthenticatedUser;
import com.bankati.user.security.CurrentUserProvider;
import com.bankati.user.service.UserService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Exemple de référence pour les équipes : contrôleur mince, validation des DTO,
 * contrôle du rôle en entrée, logique métier dans le service.
 *
 * L'utilisateur à l'origine de la requête est celui du jeton signé (voir CurrentUserProvider).
 */
@RestController
@RequestMapping("/api/users")
@Tag(name = "Utilisateurs")
public class UserController {

    private final UserService userService;
    private final CurrentUserProvider currentUserProvider;

    public UserController(UserService userService, CurrentUserProvider currentUserProvider) {
        this.userService = userService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping
    @Operation(summary = "Créer un utilisateur (mot de passe provisoire généré par le serveur)")
    public ResponseEntity<CreatedUserResponse> create(
            @Valid @RequestBody CreateUserRequest request) {
        AuthenticatedUser caller = currentUserProvider.current();
        caller.requireAnyRole(Role.ADMIN, Role.AGENT);

        CreatedUserResponse created = userService.createUser(request, caller);
        return ResponseEntity
                .created(URI.create("/api/users/" + created.user().id()))
                .body(created);
    }

    @GetMapping
    @Operation(summary = "Lister les utilisateurs (paginé)")
    public Page<UserResponse> list(
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        currentUserProvider.current().requireAnyRole(Role.ADMIN);
        return userService.findAll(pageable);
    }

    @PostMapping("/search")
    @Operation(summary = "Retrouver un client par son numéro de téléphone exact")
    public UserResponse search(@Valid @RequestBody UserSearchRequest request) {
        AuthenticatedUser caller = currentUserProvider.current();
        caller.requireAnyRole(Role.ADMIN, Role.AGENT);
        return userService.findByPhoneNumber(request.phoneNumber(), caller);
    }

    @GetMapping("/me")
    @Operation(summary = "Consulter son propre profil")
    public UserResponse me() {
        return userService.findById(currentUserProvider.current().id());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consulter un utilisateur")
    public UserResponse findById(
            @PathVariable UUID id) {
        currentUserProvider.current().requireAnyRole(Role.ADMIN, Role.AGENT);
        return userService.findById(id);
    }

    @PatchMapping("/{id}/block")
    @Operation(summary = "Bloquer un utilisateur")
    public UserResponse block(
            @PathVariable UUID id) {
        AuthenticatedUser caller = currentUserProvider.current();
        caller.requireAnyRole(Role.ADMIN);
        return userService.block(id, caller);
    }

    @PatchMapping("/{id}/unblock")
    @Operation(summary = "Débloquer un utilisateur (par exemple après 5 échecs de connexion)")
    public UserResponse unblock(@PathVariable UUID id) {
        AuthenticatedUser caller = currentUserProvider.current();
        caller.requireAnyRole(Role.ADMIN);
        return userService.unblock(id, caller);
    }
}
