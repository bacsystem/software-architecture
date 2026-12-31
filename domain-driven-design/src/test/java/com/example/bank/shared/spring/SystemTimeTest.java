package com.example.bank.shared.spring;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class SystemTimeTest {

    // Con un reloj fijo: el de macOS ya da microsegundos y ocultaría que falta el recorte.
    @Test
    void keepsOnlyTheMicrosecondsThatPostgresStores() {
        Clock clock = Clock.fixed(Instant.parse("2026-12-31T10:00:00.123456789Z"), ZoneOffset.UTC);

        assertThat(new SystemTime(clock).now()).isEqualTo(Instant.parse("2026-12-31T10:00:00.123456Z"));
    }
}
