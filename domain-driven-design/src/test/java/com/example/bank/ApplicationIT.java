package com.example.bank;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bank.support.PostgresContainerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Arranca como en producción, sin el reloj de los tests: descubre los componentes que solo aportaría un test. */
@SpringBootTest
@Import(PostgresContainerConfig.class)
class ApplicationIT {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void startsAndLimitsTheWaitForLocks() {
        assertThat(jdbc.queryForObject("show lock_timeout", String.class)).isEqualTo("5s");
    }
}
