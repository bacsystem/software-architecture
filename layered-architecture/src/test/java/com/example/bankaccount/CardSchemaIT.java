package com.example.bankaccount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bankaccount.support.IntegrationTest;
import com.example.bankaccount.support.TestCustomers;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class CardSchemaIT {

    @Autowired
    JdbcTemplate jdbc;

    private UUID account;

    @BeforeEach
    void createAccount() {
        account = insertAccount();
    }

    @ParameterizedTest
    @ValueSource(strings = {"ACTIVE", "BLOCKED"})
    void allowsOneOpenCardPerAccount(String status) {
        insertCard(account, "CANCELLED", "1234", fingerprint());
        insertCard(account, "CANCELLED", "1234", fingerprint());
        insertCard(account, status, "1234", fingerprint());

        assertThat(jdbc.queryForObject("select count(*) from card where account_id = ?", Integer.class, account))
                .isEqualTo(3);
        assertRejected(account, "ACTIVE", "1234", fingerprint());
        assertRejected(account, "BLOCKED", "1234", fingerprint());
    }

    @Test
    void rejectsRepeatedFingerprintsAcrossAccounts() {
        String fingerprint = fingerprint();
        insertCard(account, "ACTIVE", "1234", fingerprint);

        assertRejected(insertAccount(), "ACTIVE", "1234", fingerprint);
    }

    @ParameterizedTest
    @CsvSource({"OTHER,1234", "ACTIVE,123", "ACTIVE,12a4"})
    void rejectsInvalidValues(String status, String lastFour) {
        assertRejected(account, status, lastFour, fingerprint());
    }

    @Test
    void rejectsCardsOfUnknownAccounts() {
        assertRejected(UUID.randomUUID(), "ACTIVE", "1234", fingerprint());
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "account_id", "holder_name", "last_four", "number_fingerprint", "expires_on",
            "status", "created_at"})
    void requiresEveryColumn(String column) {
        insertCard(account, "ACTIVE", "1234", fingerprint());

        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> jdbc.update("update card set " + column + " = null where account_id = ?", account))
                .withMessageContaining("not-null constraint");
    }

    @ParameterizedTest
    @CsvSource({"holder_name, 120", "number_fingerprint, 64"})
    void limitsTheLengthOfTexts(String column, int length) {
        insertCard(account, "ACTIVE", "1234", fingerprint());
        String update = "update card set " + column + " = ? where account_id = ?";

        assertThat(jdbc.update(update, "x".repeat(length), account)).isEqualTo(1);
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> jdbc.update(update, "x".repeat(length + 1), account))
                .withMessageContaining("character varying(" + length + ")");
    }

    @Test
    void indexesTheCardHistoryOfEachAccount() {
        assertThat(jdbc.queryForList("select indexdef from pg_indexes where indexname = 'card_account_history_idx'",
                String.class)).singleElement().asString().endsWith("(account_id, created_at DESC)");
    }

    private void assertRejected(UUID accountId, String status, String lastFour, String fingerprint) {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insertCard(accountId, status, lastFour, fingerprint));
    }

    private UUID insertAccount() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into account (id, customer_id, account_number, holder_name, currency, balance, created_at)
                values (?, ?, lpad(nextval('account_number_seq')::text, 14, '0'), 'Ana', 'PEN', 0, now())
                """, id, insertCustomer());
        return id;
    }

    private UUID insertCustomer() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into customer (id, document_type, document_number, first_names, last_names,
                                      phone, email, created_at)
                values (?, 'DNI', ?, 'Ana', 'Pérez', '+51987654321', 'ana@example.com', now())
                """, id, TestCustomers.nextDni());
        return id;
    }

    private void insertCard(UUID accountId, String status, String lastFour, String fingerprint) {
        jdbc.update("""
                insert into card (id, account_id, holder_name, last_four, number_fingerprint,
                                  expires_on, status, created_at)
                values (gen_random_uuid(), ?, 'Ana', ?, ?, date '2031-12-31', ?, now())
                """, accountId, lastFour, fingerprint, status);
    }

    private static String fingerprint() {
        return UUID.randomUUID().toString();
    }
}
