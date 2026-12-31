package com.example.bank.accounts.infrastructure;

import com.example.bank.accounts.application.AccountService;
import com.example.bank.customers.CustomerReactivated;
import com.example.bank.customers.CustomerSuspended;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Reacciona a Clientes en su misma transacción: si congelar falla, el cliente tampoco queda suspendido. */
@Component
class CustomerEventsListener {

    private final AccountService accounts;

    CustomerEventsListener(AccountService accounts) {
        this.accounts = accounts;
    }

    @EventListener
    void on(CustomerSuspended event) {
        accounts.freezeAllOf(event.customerId());
    }

    @EventListener
    void on(CustomerReactivated event) {
        accounts.unfreezeAllOf(event.customerId());
    }
}
