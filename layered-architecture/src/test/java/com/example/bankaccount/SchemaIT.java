package com.example.bankaccount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bankaccount.support.IntegrationTest;
import com.example.bankaccount.support.TestCustomers;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class SchemaIT {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void acceptsValidRows() {
        UUID account = insertAccount("PEN", "10.00");

        insertMovement(account, "DEPOSIT", "10.00", "10.00", null);
        insertMovement(account, "TRANSFER_OUT", "5.00", "5.00", UUID.randomUUID());

        assertThat(jdbc.queryForObject("select count(*) from movement where account_id = ?",
                Integer.class, account)).isEqualTo(2);
    }

    @ParameterizedTest
    @CsvSource({"EUR,0.00", "PEN,-0.01"})
    void rejectsInvalidAccounts(String currency, String balance) {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insertAccount(currency, balance));
    }

    @Test
    void rejectsNewAccountsWithoutAnExistingCustomer() {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insertAccount(null, "PEN", "0.00"));
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insertAccount(UUID.randomUUID(), "PEN", "0.00"));
    }

    @ParameterizedTest
    @CsvSource({
            "OTHER,1.00,1.00,false",
            "DEPOSIT,0.00,1.00,false",
            "WITHDRAWAL,1.00,-0.01,false",
            "DEPOSIT,1.00,1.00,true",
            "WITHDRAWAL,1.00,1.00,true",
            "TRANSFER_IN,1.00,1.00,false",
            "TRANSFER_OUT,1.00,1.00,false"})
    void rejectsInvalidMovements(String type, String amount, String balanceAfter, boolean withTransfer) {
        UUID account = insertAccount("USD", "0.00");
        UUID transferId = withTransfer ? UUID.randomUUID() : null;

        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insertMovement(account, type, amount, balanceAfter, transferId));
    }

    @Test
    void rejectsMovementsOfUnknownAccounts() {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insertMovement(UUID.randomUUID(), "DEPOSIT", "1.00", "1.00", null));
    }

    private UUID insertAccount(String currency, String balance) {
        return insertAccount(insertCustomer(), currency, balance);
    }

    private UUID insertAccount(UUID customer, String currency, String balance) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into account (id, customer_id, account_number, holder_name, currency, balance, created_at)
                values (?, ?, lpad(nextval('account_number_seq')::text, 14, '0'), 'Ana', ?, ?::numeric, now())
                """, id, customer, currency, balance);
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

    private void insertMovement(UUID account, String type, String amount, String balanceAfter, UUID transferId) {
        jdbc.update("""
                insert into movement (account_id, type, amount, balance_after, transfer_id, created_at)
                values (?, ?, ?::numeric, ?::numeric, ?, now())
                """, account, type, amount, balanceAfter, transferId);
    }
}
