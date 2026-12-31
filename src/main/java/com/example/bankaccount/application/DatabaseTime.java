package com.example.bankaccount.application;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/** Hora actual con la precisión que guarda PostgreSQL: sin truncar, la respuesta no coincidiría con lo guardado. */
final class DatabaseTime {

    private DatabaseTime() {
    }

    static Instant now() {
        return now(Clock.systemUTC());
    }

    static Instant now(Clock clock) {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
