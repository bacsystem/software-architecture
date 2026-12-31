package com.example.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.example.bank.accounts.application.AccountService;
import com.example.bank.support.IntegrationTest;
import com.example.bank.support.TestAccounts;
import java.sql.Connection;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
@TestPropertySource(properties = {"DB_LOCK_TIMEOUT_MS=200", "DB_POOL_SIZE=2",
        "spring.datasource.hikari.connection-timeout=500"})
class LockTimeoutIT {

    @Autowired
    MockMvc mvc;

    @Autowired
    AccountService accountService;

    @Autowired
    TestAccounts accounts;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    DataSource dataSource;

    @Autowired
    TransactionTemplate transaction;

    @Test
    void asksToRetryWhenTheAccountStaysLocked() throws Exception {
        UUID account = accounts.open("PEN", "10.00");
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            MockHttpServletResponse response = transaction.execute(status -> {
                jdbc.queryForList("select id from accounts.account where id = ? for update", account);
                // En otro hilo: en este, la petición usaría la misma transacción y no esperaría.
                try {
                    return executor.submit(() -> withdraw(account)).get(30, TimeUnit.SECONDS);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });

            assertThat(response.getStatus()).isEqualTo(503);
            assertThat(response.getContentAsString()).contains("TEMPORARILY_UNAVAILABLE");
        } finally {
            executor.shutdownNow();
        }
        assertThat(accountService.get(account).balance().format()).isEqualTo("10.00");
        assertThat(accountService.movements(account, 0, 10).totalItems()).isEqualTo(1);
        assertThat(withdraw(account).getStatus()).isEqualTo(201);
    }

    @Test
    void asksToRetryWhenNoConnectionIsFree() throws Exception {
        UUID account = accounts.open("PEN", "10.00");

        try (Connection first = dataSource.getConnection(); Connection second = dataSource.getConnection()) {
            MockHttpServletResponse response = withdraw(account);

            assertThat(response.getStatus()).isEqualTo(503);
            assertThat(response.getContentAsString()).contains("TEMPORARILY_UNAVAILABLE");
        }
        assertThat(withdraw(account).getStatus()).isEqualTo(201);
    }

    private MockHttpServletResponse withdraw(UUID account) throws Exception {
        return mvc.perform(post("/api/v1/accounts/{id}/withdrawals", account)
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": \"1.00\"}"))
                .andReturn().getResponse();
    }
}
