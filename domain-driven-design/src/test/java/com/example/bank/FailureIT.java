package com.example.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bank.accounts.application.AccountService;
import com.example.bank.accounts.domain.AccountStatus;
import com.example.bank.cards.application.CardService;
import com.example.bank.cards.domain.CardStatus;
import com.example.bank.customers.application.CustomerService;
import com.example.bank.customers.domain.CustomerStatus;
import com.example.bank.support.IntegrationTest;
import com.example.bank.support.TestAccounts;
import com.example.bank.support.TestCustomers;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

/** Si falla el último contexto, tampoco cambian los anteriores: todo ocurre en una transacción. */
@IntegrationTest
class FailureIT {

    @Autowired
    CustomerService customerService;

    @Autowired
    AccountService accountService;

    @Autowired
    CardService cards;

    @Autowired
    TestCustomers customers;

    @Autowired
    TestAccounts accounts;

    @Autowired
    JdbcTemplate jdbc;

    private UUID customer;
    private UUID account;
    private UUID otherAccount;
    private UUID card;

    @BeforeEach
    void rejectChangesInCards() {
        customer = customers.register();
        account = accounts.openFor(customer, "PEN", "0");
        otherAccount = accounts.openFor(customer, "USD", "0");
        card = cards.issue(account).card().id().value();
        jdbc.execute("""
                create function cards.reject_update() returns trigger language plpgsql as $$
                begin raise exception 'forced failure'; end $$;
                create trigger reject_update before update on cards.card
                for each row execute function cards.reject_update();
                """);
    }

    @AfterEach
    void acceptChangesInCards() {
        jdbc.execute("drop trigger if exists reject_update on cards.card;"
                + " drop function if exists cards.reject_update()");
    }

    @Test
    void aFailedSuspensionChangesNothing() {
        assertFailsWithoutChanges(() -> customerService.suspend(customer));
    }

    @Test
    void aFailedFreezeChangesNothing() {
        assertFailsWithoutChanges(() -> accountService.freeze(account));
    }

    @Test
    void aFailedClosureChangesNothing() {
        assertFailsWithoutChanges(() -> accountService.close(account));
    }

    private void assertFailsWithoutChanges(ThrowingCallable operation) {
        assertThatExceptionOfType(DataAccessException.class).isThrownBy(operation)
                .withStackTraceContaining("forced failure");

        assertThat(customerService.get(customer).status()).isEqualTo(CustomerStatus.ACTIVE);
        assertThat(accountService.get(account).status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(accountService.get(otherAccount).status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(cards.get(card).status()).isEqualTo(CardStatus.ACTIVE);
    }
}
