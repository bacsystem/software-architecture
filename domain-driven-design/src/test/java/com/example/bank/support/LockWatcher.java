package com.example.bank.support;

import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Permite a un test de concurrencia continuar solo cuando la otra transacción ya está esperando. */
@Component
public class LockWatcher {

    private final JdbcTemplate jdbc;

    LockWatcher(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void awaitBlockedTransaction() {
        await().atMost(Duration.ofSeconds(10)).pollInterval(Duration.ofMillis(20)).until(() ->
                jdbc.queryForObject("select exists (select 1 from pg_locks where not granted)", Boolean.class));
    }
}
