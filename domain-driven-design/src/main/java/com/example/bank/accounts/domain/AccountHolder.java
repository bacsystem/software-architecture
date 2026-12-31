package com.example.bank.accounts.domain;

import java.util.Objects;
import java.util.UUID;

/** Titular de una cuenta: lo que este contexto necesita saber de un cliente. Se copia al abrirla. */
public record AccountHolder(UUID customerId, String name) {

    public AccountHolder {
        Objects.requireNonNull(customerId);
        Objects.requireNonNull(name);
    }

    /** Sin el nombre, para que no llegue al log. */
    @Override
    public String toString() {
        return "AccountHolder[customerId=" + customerId + "]";
    }
}
