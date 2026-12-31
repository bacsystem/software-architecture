package com.example.bank.cards.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bank.accounts.application.AccountService;
import com.example.bank.accounts.domain.AccountStatus;
import com.example.bank.cards.application.CardService;
import com.example.bank.cards.domain.CardStatus;
import com.example.bank.customers.application.CustomerService;
import com.example.bank.support.IntegrationTest;
import com.example.bank.support.TestAccounts;
import com.example.bank.support.TestCustomers;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

/** Lo que ocurre en Tarjetas cuando cambia el estado de la cuenta. */
@IntegrationTest
class AccountEventsIT {

    @Autowired
    CardService cards;

    @Autowired
    AccountService accountService;

    @Autowired
    CustomerService customerService;

    @Autowired
    TestAccounts accounts;

    @Autowired
    TestCustomers customers;

    @Test
    void theCardFollowsTheAccountWithoutLosingItsOwnBlock() {
        UUID account = accounts.open("PEN", "0");
        UUID card = issue(account);

        accountService.freeze(account);
        assertThat(reasons(card)).containsExactly("ACCOUNT_FROZEN");
        cards.block(card);
        accountService.unfreeze(account);
        assertThat(reasons(card)).containsExactly("CARDHOLDER_REQUEST");
        cards.unblock(card);
        assertThat(cards.get(card).status()).isEqualTo(CardStatus.ACTIVE);

        accountService.close(account);
        assertThat(cards.get(card).status()).isEqualTo(CardStatus.CANCELLED);
    }

    @Test
    void theHolderCannotUnblockACardOfAFrozenAccount() {
        UUID account = accounts.open("PEN", "0");
        UUID card = issue(account);
        accountService.freeze(account);

        assertThat(cards.unblock(card).status()).isEqualTo(CardStatus.BLOCKED);
        assertThat(reasons(card)).containsExactly("ACCOUNT_FROZEN");
    }

    @Test
    void suspendingTheCustomerReachesEveryCard() {
        UUID customer = customers.register();
        UUID first = issue(accounts.openFor(customer, "PEN", "0"));
        UUID second = issue(accounts.openFor(customer, "USD", "0"));

        customerService.suspend(customer);
        assertThat(reasons(first)).containsExactly("ACCOUNT_FROZEN");
        assertThat(reasons(second)).containsExactly("ACCOUNT_FROZEN");

        customerService.reactivate(customer);
        assertThat(cards.get(first).status()).isEqualTo(CardStatus.ACTIVE);
        assertThat(cards.get(second).status()).isEqualTo(CardStatus.ACTIVE);
    }

    @Test
    void reactivatingTheCustomerKeepsTheBlockOfTheHolder() {
        UUID customer = customers.register();
        UUID card = issue(accounts.openFor(customer, "PEN", "0"));
        cards.block(card);

        customerService.suspend(customer);
        assertThat(reasons(card)).containsExactlyInAnyOrder("CARDHOLDER_REQUEST", "ACCOUNT_FROZEN");
        customerService.reactivate(customer);

        assertThat(reasons(card)).containsExactly("CARDHOLDER_REQUEST");
    }

    @Test
    void aCardCancelledDuringTheSuspensionStaysCancelled() {
        UUID customer = customers.register();
        UUID card = issue(accounts.openFor(customer, "PEN", "0"));
        customerService.suspend(customer);
        cards.cancel(card);

        customerService.reactivate(customer);

        assertThat(cards.get(card).status()).isEqualTo(CardStatus.CANCELLED);
    }

    @Test
    void anAccountWithoutCardsCanBeFrozenAndClosed() {
        UUID account = accounts.open("PEN", "0");

        accountService.freeze(account);
        accountService.unfreeze(account);
        accountService.close(account);

        assertThat(accountService.get(account).status()).isEqualTo(AccountStatus.CLOSED);
    }

    private UUID issue(UUID account) {
        return cards.issue(account).card().id().value();
    }

    private List<String> reasons(UUID card) {
        return cards.get(card).blockReasons().stream().sorted().map(Enum::name).toList();
    }
}
