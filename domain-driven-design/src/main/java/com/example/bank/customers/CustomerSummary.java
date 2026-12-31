package com.example.bank.customers;

import java.util.UUID;

/** Lo que otros contextos pueden saber de un cliente. Sin documento, celular ni correo. */
public record CustomerSummary(UUID id, String fullName, boolean active) {

    /** Sin el nombre, para que no llegue al log. */
    @Override
    public String toString() {
        return "CustomerSummary[id=" + id + ", active=" + active + "]";
    }
}
