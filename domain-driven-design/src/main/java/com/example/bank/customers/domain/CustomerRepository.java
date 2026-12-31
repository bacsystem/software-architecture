package com.example.bank.customers.domain;

import java.util.Optional;

public interface CustomerRepository {

    /** Guarda un cliente nuevo. Devuelve false, sin guardarlo, si su documento ya existe. */
    boolean add(Customer customer);

    Optional<Customer> find(CustomerId id);

    /** Lee el cliente y lo reserva para cambiarlo hasta que termine la transacción. */
    Optional<Customer> lock(CustomerId id);

    void save(Customer customer);
}
