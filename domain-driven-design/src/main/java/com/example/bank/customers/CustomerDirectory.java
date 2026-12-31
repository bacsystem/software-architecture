package com.example.bank.customers;

import java.util.Optional;
import java.util.UUID;

/** Consulta de clientes para los demás contextos. */
public interface CustomerDirectory {

    Optional<CustomerSummary> find(UUID customerId);

    /**
     * Como {@link #find}, e impide que el cliente se suspenda o reactive hasta que termine la transacción,
     * que debe existir. Varias transacciones pueden tenerlo a la vez.
     */
    Optional<CustomerSummary> findLocked(UUID customerId);
}
