package com.example.bank.accounts.infrastructure;

import com.example.bank.accounts.application.AccountHolders;
import com.example.bank.accounts.domain.AccountHolder;
import com.example.bank.accounts.domain.Applicant;
import com.example.bank.customers.CustomerDirectory;
import com.example.bank.customers.CustomerSummary;
import com.example.bank.shared.NotFoundException;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Capa anticorrupción frente a Clientes: traduce un cliente a un solicitante, sin decidir si puede abrir la cuenta.
 * Si Clientes cambia su lenguaje publicado, solo cambian esta clase y {@link CustomerEventsListener}.
 */
@Component
class CustomersTranslator implements AccountHolders {

    private final CustomerDirectory customers;

    CustomersTranslator(CustomerDirectory customers) {
        this.customers = customers;
    }

    @Override
    public Applicant lockApplicant(UUID customerId) {
        CustomerSummary customer = customers.findLocked(customerId).orElseThrow(() -> notFound(customerId));
        return new Applicant(new AccountHolder(customer.id(), customer.fullName()), !customer.active());
    }

    @Override
    public void requireExisting(UUID customerId) {
        if (customers.find(customerId).isEmpty()) {
            throw notFound(customerId);
        }
    }

    private static NotFoundException notFound(UUID customerId) {
        return new NotFoundException(CUSTOMER_NOT_FOUND, "No existe el cliente " + customerId);
    }
}
