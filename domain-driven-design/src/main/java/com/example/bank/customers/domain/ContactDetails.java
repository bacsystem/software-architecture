package com.example.bank.customers.domain;

import java.util.Objects;

/** Cómo contactar a un cliente. Se cambia completo. */
public record ContactDetails(PhoneNumber phone, EmailAddress email) {

    public ContactDetails {
        Objects.requireNonNull(phone);
        Objects.requireNonNull(email);
    }
}
