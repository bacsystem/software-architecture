package com.example.bank.accounts.web;

import com.example.bank.accounts.application.AccountHolders;
import com.example.bank.accounts.application.AccountService;
import com.example.bank.shared.web.ApiErrors;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** La ruta empieza por el cliente, pero las cuentas son de este contexto. */
@RestController
@RequestMapping("/api/v1/customers/{id}/accounts")
class HolderAccountsController {

    private final AccountService service;

    HolderAccountsController(AccountService service) {
        this.service = service;
    }

    @GetMapping
    @ApiErrors(notFound = AccountHolders.CUSTOMER_NOT_FOUND)
    ResponseEntity<AccountListResponse> accounts(@PathVariable UUID id) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(AccountListResponse.from(service.listByHolder(id)));
    }
}
