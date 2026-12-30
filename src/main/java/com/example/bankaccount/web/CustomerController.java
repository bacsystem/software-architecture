package com.example.bankaccount.web;

import com.example.bankaccount.application.AccountService;
import com.example.bankaccount.application.CustomerService;
import com.example.bankaccount.domain.Customer;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Las respuestas con datos del cliente llevan no-store: ninguna caché debe conservarlas. */
@RestController
@RequestMapping("/api/v1/customers")
class CustomerController {

    private final CustomerService service;
    private final AccountService accounts;

    CustomerController(CustomerService service, AccountService accounts) {
        this.service = service;
        this.accounts = accounts;
    }

    // springdoc no deduce el 201 de ResponseEntity.created; lo toma de @ResponseStatus.
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @ApiErrors({ErrorCode.VALIDATION_ERROR, ErrorCode.CUSTOMER_ALREADY_EXISTS})
    ResponseEntity<CustomerResponse> create(@Valid @RequestBody CreateCustomerRequest request) {
        CustomerResponse customer = CustomerResponse.from(service.create(request.toNewCustomer()));
        return ResponseEntity.created(URI.create("/api/v1/customers/" + customer.id()))
                .cacheControl(CacheControl.noStore())
                .body(customer);
    }

    @GetMapping("/{id}")
    @ApiErrors({ErrorCode.VALIDATION_ERROR, ErrorCode.CUSTOMER_NOT_FOUND})
    ResponseEntity<CustomerResponse> get(@PathVariable UUID id) {
        return uncached(service.get(id));
    }

    @PutMapping("/{id}/contact")
    @ApiErrors({ErrorCode.VALIDATION_ERROR, ErrorCode.CUSTOMER_NOT_FOUND})
    ResponseEntity<CustomerResponse> changeContact(@PathVariable UUID id,
            @Valid @RequestBody ContactRequest request) {
        return uncached(service.changeContact(id, request.phone(), request.email()));
    }

    @GetMapping("/{id}/accounts")
    @ApiErrors({ErrorCode.VALIDATION_ERROR, ErrorCode.CUSTOMER_NOT_FOUND})
    AccountListResponse accounts(@PathVariable UUID id) {
        return AccountListResponse.from(accounts.listByCustomer(id));
    }

    private static ResponseEntity<CustomerResponse> uncached(Customer customer) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(CustomerResponse.from(customer));
    }
}
