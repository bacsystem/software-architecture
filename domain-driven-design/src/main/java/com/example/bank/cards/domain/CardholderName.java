package com.example.bank.cards.domain;

import java.util.Objects;

/** Nombre impreso en la tarjeta. */
public record CardholderName(String value) {

    public CardholderName {
        Objects.requireNonNull(value);
    }

    /** Sin el nombre, para que no llegue al log. */
    @Override
    public String toString() {
        return "CardholderName[]";
    }
}
