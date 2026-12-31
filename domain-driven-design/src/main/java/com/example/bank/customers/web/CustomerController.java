package com.example.bank.customers.web;

import com.example.bank.customers.application.CustomerService;
import com.example.bank.customers.domain.Customer;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Las respuestas llevan datos del cliente y por eso no-store: ninguna caché debe conservarlas. */
@RestController
@RequestMapping("/api/v1/customers")
class CustomerController {

    private final CustomerService service;

    CustomerController(CustomerService service) {
        this.service = service;
    }

    // springdoc no deduce el 201 de ResponseEntity.created; lo toma de @ResponseStatus.
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @ApiErrors(rules = "CUSTOMER_ALREADY_EXISTS", locks = true)
    ResponseEntity<CustomerResponse> create(@Valid @RequestBody CreateCustomerRequest request) {
        CustomerResponse customer = CustomerResponse.from(
                service.register(request.toDocument(), request.toFullName(), request.toContactDetails()));
        return ResponseEntity.created(URI.create("/api/v1/customers/" + customer.id()))
                .cacheControl(CacheControl.noStore())
                .body(customer);
    }

    @GetMapping("/{id}")
    @ApiErrors(notFound = CustomerService.CUSTOMER_NOT_FOUND)
    ResponseEntity<CustomerResponse> get(@PathVariable UUID id) {
        return uncached(service.get(id));
    }

    @PutMapping("/{id}/contact")
    @ApiErrors(notFound = CustomerService.CUSTOMER_NOT_FOUND, locks = true)
    ResponseEntity<CustomerResponse> changeContact(@PathVariable UUID id,
            @Valid @RequestBody ContactRequest request) {
        return uncached(service.changeContact(id, request.toContactDetails()));
    }

    @PostMapping("/{id}/suspend")
    @ApiErrors(notFound = CustomerService.CUSTOMER_NOT_FOUND, locks = true)
    ResponseEntity<CustomerResponse> suspend(@PathVariable UUID id) {
        return uncached(service.suspend(id));
    }

    @PostMapping("/{id}/reactivate")
    @ApiErrors(notFound = CustomerService.CUSTOMER_NOT_FOUND, locks = true)
    ResponseEntity<CustomerResponse> reactivate(@PathVariable UUID id) {
        return uncached(service.reactivate(id));
    }

    private static ResponseEntity<CustomerResponse> uncached(Customer customer) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(CustomerResponse.from(customer));
    }
}
