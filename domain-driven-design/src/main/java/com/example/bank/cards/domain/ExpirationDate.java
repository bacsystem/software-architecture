package com.example.bank.cards.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Objects;

/** Último día en que vale la tarjeta. */
public record ExpirationDate(LocalDate value) {

    private static final int VALIDITY_YEARS = 5;

    public ExpirationDate {
        Objects.requireNonNull(value);
    }

    /** Fin del mes de emisión, cinco años después, en UTC. */
    public static ExpirationDate forCardIssuedAt(Instant at) {
        YearMonth issued = YearMonth.from(at.atOffset(ZoneOffset.UTC));
        return new ExpirationDate(issued.plusYears(VALIDITY_YEARS).atEndOfMonth());
    }
}
