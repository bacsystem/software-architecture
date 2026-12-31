package com.example.bank.shared.spring;

import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.stereotype.Component;

/** Hora actual con la precisión que guarda PostgreSQL: sin truncar, la respuesta no coincidiría con lo guardado. */
@Component
public class SystemTime {

    private final Clock clock;

    public SystemTime(Clock clock) {
        this.clock = clock;
    }

    public Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.MICROS);
    }
}
