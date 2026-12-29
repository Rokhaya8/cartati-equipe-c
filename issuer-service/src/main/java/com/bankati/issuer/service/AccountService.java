package com.bankati.issuer.service;

import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import com.bankati.issuer.client.UserDirectory;
import com.bankati.issuer.domain.Account;
import com.bankati.issuer.domain.AccountType;
import com.bankati.issuer.domain.Money;
import com.bankati.issuer.dto.AccountResponse;
import com.bankati.issuer.dto.OpenAccountRequest;
import com.bankati.issuer.dto.OperationResponse;
import com.bankati.issuer.repository.AccountRepository;
import com.bankati.issuer.repository.AuthorizationRepository;

@Service
public class AccountService {

    private static final Logger log = LoggerFactory.getLogger(AccountService.class);
    private static final int PAGE_SIZE = 20;

    private final AccountRepository accounts;
    private final AuthorizationRepository authorizations;
    private final UserDirectory users;
    private final AccountNumbers accountNumbers;

    public AccountService(AccountRepository accounts, AuthorizationRepository authorizations, UserDirectory users,
                          AccountNumbers accountNumbers) {
        this.accounts = accounts;
        this.authorizations = authorizations;
        this.users = users;
        this.accountNumbers = accountNumbers;
    }

    /** Pas de @Transactional : l'appel HTTP à user-service bloquerait une connexion à la base. */
    public AccountResponse open(OpenAccountRequest request, UUID agentId, String agentToken) {
        UserDirectory.UserView client = users.requireClient(request.ownerId(), agentToken);
        Account account = accounts.save(Account.open(accountNumbers.next(), client.id(),
                client.firstName() + " " + client.lastName(), Money.fromCents(request.initialDeposit()), agentId));
        log.info("Compte ouvert id={} client={} par={}", account.getId(), client.id(), agentId);
        return AccountResponse.of(account);
    }

    /** Comptes bancaires seulement. L'argent d'une carte prépayée s'affiche avec la carte. */
    public List<AccountResponse> findByOwner(UUID ownerId) {
        return accounts.findByOwnerIdAndTypeOrderByCreatedAt(ownerId, AccountType.COURANT).stream()
                .map(AccountResponse::of).toList();
    }

    public Page<OperationResponse> operations(UUID ownerId, int page) {
        return authorizations.findByOwner(ownerId, PageRequest.of(page, PAGE_SIZE)).map(OperationResponse::of);
    }
}
