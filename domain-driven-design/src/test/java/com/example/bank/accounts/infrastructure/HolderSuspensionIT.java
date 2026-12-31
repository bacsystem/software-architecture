package com.example.bank.accounts.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bank.accounts.AccountFrozen;
import com.example.bank.accounts.application.AccountService;
import com.example.bank.accounts.domain.AccountRule;
import com.example.bank.accounts.domain.Currency;
import com.example.bank.customers.application.CustomerService;
import com.example.bank.shared.BusinessRuleException;
import com.example.bank.support.IntegrationTest;
import com.example.bank.support.TestAccounts;
import com.example.bank.support.TestCustomers;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;

/** Lo que ocurre en Cuentas cuando Clientes suspende o reactiva al titular. */
@IntegrationTest
@RecordApplicationEvents
class HolderSuspensionIT {

    @Autowired
    CustomerService customerService;

    @Autowired
    AccountService accountService;

    @Autowired
    TestCustomers customers;

    @Autowired
    TestAccounts accounts;

    @Autowired
    ApplicationEvents events;

    @Test
    void reactivatingOnlyUndoesTheSuspension() {
        UUID customer = customers.register();
        UUID active = accounts.openFor(customer, "PEN", "10.00");
        UUID frozenBefore = accounts.openFor(customer, "PEN", "10.00");
        UUID frozenDuring = accounts.openFor(customer, "PEN", "10.00");
        UUID closed = accounts.openFor(customer, "PEN", "0");
        accountService.freeze(frozenBefore);
        accountService.close(closed);

        customerService.suspend(customer);
        accountService.freeze(frozenDuring);
        assertThat(statuses(active, frozenBefore, frozenDuring, closed))
                .containsExactly("FROZEN", "FROZEN", "FROZEN", "CLOSED");

        customerService.reactivate(customer);
        assertThat(statuses(active, frozenBefore, frozenDuring, closed))
                .containsExactly("ACTIVE", "FROZEN", "FROZEN", "CLOSED");
    }

    @Test
    void suspendingTwiceFreezesOnce() {
        UUID customer = customers.register();
        UUID account = accounts.openFor(customer, "PEN", "10.00");

        customerService.suspend(customer);
        customerService.suspend(customer);

        assertThat(statuses(account)).containsExactly("FROZEN");
        assertThat(events.stream(AccountFrozen.class)).extracting(AccountFrozen::accountId).containsExactly(account);
    }

    @Test
    void doesNotTouchTheAccountsOfOtherCustomers() {
        UUID customer = customers.register();
        UUID other = accounts.open("PEN", "0");

        customerService.suspend(customer);

        assertThat(statuses(other)).containsExactly("ACTIVE");
    }

    @Test
    void aSuspendedCustomerListsButDoesNotOpenAccounts() {
        UUID customer = customers.register();
        UUID account = accounts.openFor(customer, "PEN", "0");
        customerService.suspend(customer);

        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> accountService.open(customer, Currency.PEN))
                .satisfies(e -> assertThat(e.rule()).isEqualTo(AccountRule.CUSTOMER_SUSPENDED));

        assertThat(accountService.listByHolder(customer)).extracting(found -> found.id().value())
                .containsExactly(account);
    }

    private List<String> statuses(UUID... accountIds) {
        return Stream.of(accountIds).map(id -> accountService.get(id).status().name()).toList();
    }
}
