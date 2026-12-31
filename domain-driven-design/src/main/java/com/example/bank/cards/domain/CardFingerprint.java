package com.example.bank.cards.domain;

import java.util.Objects;

/** Identifica un número de tarjeta sin revelarlo. Dos tarjetas no pueden tener la misma. */
public record CardFingerprint(String value) {

    public CardFingerprint {
        Objects.requireNonNull(value);
    }
}
