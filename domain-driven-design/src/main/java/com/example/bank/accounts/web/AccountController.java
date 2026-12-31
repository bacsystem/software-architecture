package com.example.bank.accounts.web;

import com.example.bank.accounts.application.AccountHolders;
import com.example.bank.accounts.application.AccountService;
import com.example.bank.accounts.domain.Account;
import com.example.bank.accounts.domain.Currency;
import com.example.bank.shared.web.ApiErrors;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Las respuestas llevan el nombre del titular y por eso no-store. */
@RestController
@RequestMapping("/api/v1/accounts")
class AccountController {

    private final AccountService service;

    AccountController(AccountService service) {
        this.service = service;
    }

    // springdoc no deduce el 201 de ResponseEntity.created; lo toma de @ResponseStatus.
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @ApiErrors(notFound = AccountHolders.CUSTOMER_NOT_FOUND, rules = "CUSTOMER_SUSPENDED", locks = true)
    ResponseEntity<AccountResponse> open(@Valid @RequestBody OpenAccountRequest request) {
        AccountResponse account = AccountResponse.from(
                service.open(request.customerId(), Currency.valueOf(request.currency())));
        return ResponseEntity.created(URI.create("/api/v1/accounts/" + account.id()))
                .cacheControl(CacheControl.noStore())
                .body(account);
    }

    @GetMapping("/{id}")
    @ApiErrors(notFound = AccountService.ACCOUNT_NOT_FOUND)
    ResponseEntity<AccountResponse> get(@PathVariable UUID id) {
        return uncached(service.get(id));
    }

    @PostMapping("/{id}/freeze")
    @ApiErrors(notFound = AccountService.ACCOUNT_NOT_FOUND, rules = "ACCOUNT_CLOSED", locks = true)
    ResponseEntity<AccountResponse> freeze(@PathVariable UUID id) {
        return uncached(service.freeze(id));
    }

    @PostMapping("/{id}/unfreeze")
    @ApiErrors(notFound = AccountService.ACCOUNT_NOT_FOUND, rules = "ACCOUNT_CLOSED", locks = true)
    ResponseEntity<AccountResponse> unfreeze(@PathVariable UUID id) {
        return uncached(service.unfreeze(id));
    }

    @PostMapping("/{id}/close")
    @ApiErrors(notFound = AccountService.ACCOUNT_NOT_FOUND, rules = {"ACCOUNT_FROZEN", "ACCOUNT_NOT_EMPTY"},
            locks = true)
    ResponseEntity<AccountResponse> close(@PathVariable UUID id) {
        return uncached(service.close(id));
    }

    private static ResponseEntity<AccountResponse> uncached(Account account) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(AccountResponse.from(account));
    }
}
