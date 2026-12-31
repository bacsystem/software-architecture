package com.example.bankaccount.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class DatabaseTimeTest {

    // Con un reloj fijo: el de macOS ya da microsegundos y ocultaría que falta el recorte.
    @Test
    void keepsOnlyTheMicrosecondsThatPostgresStores() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-31T10:00:00.123456789Z"), ZoneOffset.UTC);

        assertThat(DatabaseTime.now(clock)).isEqualTo(Instant.parse("2026-12-31T10:00:00.123456Z"));
    }
}
