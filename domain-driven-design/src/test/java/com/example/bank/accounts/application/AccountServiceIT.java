package com.example.bank.accounts.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bank.accounts.AccountClosed;
import com.example.bank.accounts.AccountDirectory;
import com.example.bank.accounts.AccountFrozen;
import com.example.bank.accounts.AccountSummary;
import com.example.bank.accounts.AccountSummary.Standing;
import com.example.bank.accounts.AccountUnfrozen;
import com.example.bank.accounts.domain.Account;
import com.example.bank.accounts.domain.AccountRule;
import com.example.bank.accounts.domain.AccountStatus;
import com.example.bank.accounts.domain.Currency;
import com.example.bank.accounts.domain.FreezeReason;
import com.example.bank.shared.BusinessRuleException;
import com.example.bank.shared.NotFoundException;
import com.example.bank.support.IntegrationTest;
import com.example.bank.support.TestAccounts;
import com.example.bank.support.TestCustomers;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.IllegalTransactionStateException;

@IntegrationTest
@RecordApplicationEvents
class AccountServiceIT {

    @Autowired
    AccountService service;

    @Autowired
    AccountDirectory directory;

    @Autowired
    TestCustomers customers;

    @Autowired
    TestAccounts accounts;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ApplicationEvents events;

    @Test
    void opensAccountsInTheNameOfTheCustomer() {
        UUID customer = customers.register();

        Account opened = service.open(customer, Currency.USD);

        Account found = service.get(opened.id().value());
        assertThat(found.holder().customerId()).isEqualTo(customer);
        assertThat(found.holder().name()).isEqualTo("Ana Pérez");
        assertThat(found.number()).isEqualTo(opened.number());
        assertThat(found.balance().format()).isEqualTo("0.00");
        assertThat(found.currency()).isEqualTo(Currency.USD);
        assertThat(found.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(found.createdAt()).isEqualTo(opened.createdAt());
        assertThat(service.movements(opened.id().value(), 0, 20).items()).isEmpty();
    }

    @Test
    void listsOnlyTheAccountsOfTheHolderNewestFirst() {
        UUID ana = customers.register();
        UUID luis = customers.register();
        assertThat(service.listByHolder(ana)).isEmpty();

        UUID first = accounts.openFor(ana, "PEN", "0");
        accounts.openFor(luis, "PEN", "0");
        UUID second = accounts.openFor(ana, "PEN", "0");

        assertThat(service.listByHolder(ana)).extracting(account -> account.id().value())
                .containsExactly(second, first);
    }

    @Test
    void doesNotOpenAccountsForUnknownCustomers() {
        UUID unknown = UUID.randomUUID();

        assertNotFound("CUSTOMER_NOT_FOUND", () -> service.open(unknown, Currency.PEN));
        assertNotFound("CUSTOMER_NOT_FOUND", () -> service.listByHolder(unknown));
        assertThat(jdbc.queryForObject("select count(*) from accounts.account where holder_id = ?",
                Integer.class, unknown)).isZero();
    }

    @Test
    void rejectsUnknownAccounts() {
        UUID unknown = UUID.randomUUID();

        assertNotFound("ACCOUNT_NOT_FOUND", () -> service.get(unknown));
        assertNotFound("ACCOUNT_NOT_FOUND", () -> service.movements(unknown, 0, 20));
        assertNotFound("ACCOUNT_NOT_FOUND", () -> service.freeze(unknown));
        assertNotFound("ACCOUNT_NOT_FOUND", () -> service.unfreeze(unknown));
        assertNotFound("ACCOUNT_NOT_FOUND", () -> service.close(unknown));
        assertThat(directory.find(unknown)).isEmpty();
    }

    @Test
    void freezesAndUnfreezesPublishingOneEventPerChange() {
        UUID id = accounts.open("PEN", "10.00");

        service.freeze(id);
        service.freeze(id);
        assertThat(service.get(id).freezeReasons()).containsExactly(FreezeReason.BANK_ORDER);
        service.unfreeze(id);
        service.unfreeze(id);

        assertThat(service.get(id).status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(events.stream(AccountFrozen.class)).extracting(AccountFrozen::accountId).containsExactly(id);
        assertThat(events.stream(AccountUnfrozen.class)).extracting(AccountUnfrozen::accountId).containsExactly(id);
    }

    @Test
    void closesOnceAndForever() {
        UUID id = accounts.open("PEN", "0");

        Account closed = service.close(id);
        service.close(id);

        assertThat(service.get(id).status()).isEqualTo(AccountStatus.CLOSED);
        assertThat(service.get(id).closedAt()).isEqualTo(closed.closedAt());
        assertThat(events.stream(AccountClosed.class)).extracting(AccountClosed::accountId).containsExactly(id);
        assertRule(AccountRule.ACCOUNT_CLOSED, () -> service.freeze(id));
        assertRule(AccountRule.ACCOUNT_CLOSED, () -> service.unfreeze(id));
    }

    @Test
    void doesNotCloseAccountsWithMoneyOrFrozen() {
        UUID funded = accounts.open("PEN", "0.01");
        UUID frozen = accounts.open("PEN", "0");
        service.freeze(frozen);

        assertRule(AccountRule.ACCOUNT_NOT_EMPTY, () -> service.close(funded));
        assertRule(AccountRule.ACCOUNT_FROZEN, () -> service.close(frozen));

        assertThat(service.get(funded).status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(service.get(frozen).status()).isEqualTo(AccountStatus.FROZEN);
        assertThat(events.stream(AccountClosed.class)).isEmpty();
    }

    @Test
    void theDirectoryPublishesOnlyWhatOtherContextsNeed() {
        UUID id = accounts.open("PEN", "0");
        assertThat(directory.find(id)).contains(new AccountSummary(id, "Ana Pérez", Standing.ACTIVE));

        service.freeze(id);
        assertThat(directory.find(id)).get().extracting(AccountSummary::standing).isEqualTo(Standing.FROZEN);

        service.unfreeze(id);
        service.close(id);
        assertThat(directory.find(id)).get().extracting(AccountSummary::standing).isEqualTo(Standing.CLOSED);
    }

    // Sin transacción, el bloqueo se soltaría al volver y no protegería nada.
    @Test
    void theDirectoryNeedsATransactionToLock() {
        assertThatExceptionOfType(IllegalTransactionStateException.class)
                .isThrownBy(() -> directory.findLocked(UUID.randomUUID()));
    }

    private static void assertNotFound(String code, ThrowingCallable operation) {
        assertThatExceptionOfType(NotFoundException.class).isThrownBy(operation)
                .satisfies(e -> assertThat(e.code()).isEqualTo(code));
    }

    private static void assertRule(AccountRule rule, ThrowingCallable operation) {
        assertThatExceptionOfType(BusinessRuleException.class).isThrownBy(operation)
                .satisfies(e -> assertThat(e.rule()).isEqualTo(rule));
    }
}
