package com.example.bank.accounts.domain;

import static com.example.bank.accounts.domain.AccountFixtures.LIMITS;
import static com.example.bank.accounts.domain.AccountFixtures.NOON;
import static com.example.bank.accounts.domain.AccountFixtures.assertRule;
import static com.example.bank.accounts.domain.AccountFixtures.empty;
import static com.example.bank.accounts.domain.AccountFixtures.funded;
import static com.example.bank.accounts.domain.AccountFixtures.pen;
import static com.example.bank.accounts.domain.FreezeReason.BANK_ORDER;
import static com.example.bank.accounts.domain.FreezeReason.HOLDER_SUSPENDED;
import static org.assertj.core.api.Assertions.assertThat;

import com.example.bank.accounts.AccountClosed;
import com.example.bank.accounts.AccountFrozen;
import com.example.bank.accounts.AccountUnfrozen;
import org.junit.jupiter.api.Test;

class AccountStatusTest {

    @Test
    void theFirstReasonFreezesTheAccount() {
        Account account = empty(Currency.PEN);

        account.freeze(BANK_ORDER, NOON);

        assertState(account, AccountStatus.FROZEN, BANK_ORDER);
        assertThat(account.pullEvents()).containsExactly(new AccountFrozen(account.id().value(), NOON));
    }

    @Test
    void repeatingAReasonChangesNothing() {
        Account account = frozen(BANK_ORDER);

        account.freeze(BANK_ORDER, NOON);

        assertState(account, AccountStatus.FROZEN, BANK_ORDER);
        assertThat(account.pullEvents()).isEmpty();
    }

    @Test
    void aSecondReasonIsAddedWithoutAnotherEvent() {
        Account account = frozen(BANK_ORDER);

        account.freeze(HOLDER_SUSPENDED, NOON);

        assertState(account, AccountStatus.FROZEN, BANK_ORDER, HOLDER_SUSPENDED);
        assertThat(account.pullEvents()).isEmpty();
    }

    @Test
    void staysFrozenWhileAReasonRemains() {
        Account account = frozen(BANK_ORDER, HOLDER_SUSPENDED);

        account.unfreeze(HOLDER_SUSPENDED, NOON);

        assertState(account, AccountStatus.FROZEN, BANK_ORDER);
        assertThat(account.pullEvents()).isEmpty();
    }

    @Test
    void removingAnAbsentReasonChangesNothing() {
        Account account = frozen(HOLDER_SUSPENDED);

        account.unfreeze(BANK_ORDER, NOON);

        assertState(account, AccountStatus.FROZEN, HOLDER_SUSPENDED);
        assertThat(account.pullEvents()).isEmpty();
    }

    @Test
    void unfreezingAnActiveAccountChangesNothing() {
        Account account = empty(Currency.PEN);

        account.unfreeze(BANK_ORDER, NOON);

        assertState(account, AccountStatus.ACTIVE);
        assertThat(account.pullEvents()).isEmpty();
    }

    @Test
    void removingTheLastReasonActivatesTheAccount() {
        Account account = frozen(BANK_ORDER);

        account.unfreeze(BANK_ORDER, NOON);

        assertState(account, AccountStatus.ACTIVE);
        assertThat(account.pullEvents()).containsExactly(new AccountUnfrozen(account.id().value(), NOON));
    }

    @Test
    void aFrozenAccountReceivesMoney() {
        Account account = frozen(BANK_ORDER);

        account.deposit(pen("10.00"), NOON);

        assertThat(account.balance()).isEqualTo(pen("10.00"));
        assertThat(account.pullEvents()).isEmpty();
    }

    @Test
    void aFrozenAccountReportsItsStatusBeforeItsBalance() {
        Account account = frozen(BANK_ORDER);

        assertRule(AccountRule.ACCOUNT_FROZEN, () -> account.withdraw(pen("10.00"), LIMITS, NOON));
        assertThat(account.pullEvents()).isEmpty();
    }

    @Test
    void closesAnEmptyAccount() {
        Account account = empty(Currency.PEN);

        account.close(NOON);

        assertState(account, AccountStatus.CLOSED);
        assertThat(account.closedAt()).isEqualTo(NOON);
        assertThat(account.pullEvents()).containsExactly(new AccountClosed(account.id().value(), NOON));
    }

    @Test
    void doesNotCloseAnAccountWithMoney() {
        Account account = funded(Currency.PEN, "0.01");

        assertRule(AccountRule.ACCOUNT_NOT_EMPTY, () -> account.close(NOON));

        assertState(account, AccountStatus.ACTIVE);
        assertThat(account.pullEvents()).isEmpty();
    }

    @Test
    void doesNotCloseAFrozenAccount() {
        Account account = frozen(BANK_ORDER);

        assertRule(AccountRule.ACCOUNT_FROZEN, () -> account.close(NOON));

        assertState(account, AccountStatus.FROZEN, BANK_ORDER);
        assertThat(account.pullEvents()).isEmpty();
    }

    @Test
    void closingTwiceKeepsTheFirstDate() {
        Account account = closed();

        account.close(NOON.plusSeconds(1));

        assertThat(account.closedAt()).isEqualTo(NOON);
        assertThat(account.pullEvents()).isEmpty();
    }

    @Test
    void aClosedAccountAcceptsNothing() {
        Account account = closed();

        assertRule(AccountRule.ACCOUNT_CLOSED, () -> account.deposit(pen("1.00"), NOON));
        assertRule(AccountRule.ACCOUNT_CLOSED, () -> account.withdraw(pen("1.00"), LIMITS, NOON));
        assertRule(AccountRule.ACCOUNT_CLOSED, () -> account.freeze(BANK_ORDER, NOON));
        assertRule(AccountRule.ACCOUNT_CLOSED, () -> account.unfreeze(BANK_ORDER, NOON));
        assertState(account, AccountStatus.CLOSED);
        assertThat(account.pullEvents()).isEmpty();
    }

    private static Account frozen(FreezeReason... reasons) {
        Account account = empty(Currency.PEN);
        for (FreezeReason reason : reasons) {
            account.freeze(reason, NOON);
        }
        account.pullEvents();
        return account;
    }

    private static Account closed() {
        Account account = empty(Currency.PEN);
        account.close(NOON);
        account.pullEvents();
        return account;
    }

    private static void assertState(Account account, AccountStatus status, FreezeReason... reasons) {
        assertThat(account.status()).isEqualTo(status);
        assertThat(account.freezeReasons()).containsExactlyInAnyOrder(reasons);
    }
}
