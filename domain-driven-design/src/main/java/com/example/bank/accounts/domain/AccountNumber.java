package com.example.bank.accounts.domain;

import java.util.Locale;

/** Número con el que las personas reconocen la cuenta: 14 dígitos. */
public record AccountNumber(String value) {

    public AccountNumber {
        if (value == null || !value.matches("[0-9]{14}")) {
            throw new IllegalArgumentException("Número de cuenta no válido");
        }
    }

    public static AccountNumber of(long sequence) {
        return new AccountNumber(String.format(Locale.ROOT, "%014d", sequence));
    }
}
