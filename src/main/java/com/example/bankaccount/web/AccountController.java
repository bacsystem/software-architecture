package com.example.bankaccount.web;

import com.example.bankaccount.application.AccountService;
import com.example.bankaccount.domain.Currency;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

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
    @ApiErrors({ErrorCode.VALIDATION_ERROR, ErrorCode.CUSTOMER_NOT_FOUND})
    ResponseEntity<AccountResponse> open(@Valid @RequestBody OpenAccountRequest request) {
        AccountResponse account = AccountResponse.from(
                service.open(request.customerId(), Currency.valueOf(request.currency())));
        return ResponseEntity.created(URI.create("/api/v1/accounts/" + account.id())).body(account);
    }

    @GetMapping("/{id}")
    @ApiErrors({ErrorCode.VALIDATION_ERROR, ErrorCode.ACCOUNT_NOT_FOUND})
    AccountResponse get(@PathVariable UUID id) {
        return AccountResponse.from(service.get(id));
    }
}
