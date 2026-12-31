package com.example.bank.accounts.domain;

import static com.example.bank.accounts.domain.AccountFixtures.LIMITS;
import static com.example.bank.accounts.domain.AccountFixtures.NOON;
import static com.example.bank.accounts.domain.AccountFixtures.assertRule;
import static com.example.bank.accounts.domain.AccountFixtures.empty;
import static com.example.bank.accounts.domain.AccountFixtures.funded;
import static com.example.bank.accounts.domain.AccountFixtures.pen;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class FundsTransferTest {

    private final FundsTransfer transfers = new FundsTransfer();

    @Test
    void movesTheMoneyWithLinkedMovements() {
        Account source = funded(Currency.PEN, "100.00");
        Account target = funded(Currency.PEN, "5.00");

        FundsTransfer.Result result = transfer(source, target, "40.00");

        assertThat(source.balance()).isEqualTo(pen("60.00"));
        assertThat(target.balance()).isEqualTo(pen("45.00"));
        assertThat(result.out().type()).isEqualTo(MovementType.TRANSFER_OUT);
        assertThat(result.out().accountId()).isEqualTo(source.id());
        assertThat(result.out().balanceAfter()).isEqualTo(pen("60.00"));
        assertThat(result.in().type()).isEqualTo(MovementType.TRANSFER_IN);
        assertThat(result.in().accountId()).isEqualTo(target.id());
        assertThat(result.in().balanceAfter()).isEqualTo(pen("45.00"));
        assertThat(result.transferId()).isNotNull()
                .isEqualTo(result.out().transferId()).isEqualTo(result.in().transferId());
    }

    @Test
    void countsTowardsTheDailyLimitOfTheSourceOnly() {
        Account source = funded(Currency.PEN, "10000.00");
        Account target = funded(Currency.PEN, "5000.00");
        source.withdraw(pen("3000.00"), LIMITS, NOON);

        transfer(source, target, "2000.00");

        assertRule(AccountRule.DAILY_LIMIT_EXCEEDED, () -> transfer(source, target, "0.01"));
        assertRule(AccountRule.DAILY_LIMIT_EXCEEDED, () -> source.withdraw(pen("0.01"), LIMITS, NOON));
        target.withdraw(pen("5000.00"), LIMITS, NOON);
        assertThat(target.balance()).isEqualTo(pen("2000.00"));
    }

    // Cada caso incumple también todas las reglas siguientes: solo se informa de la primera.
    @Test
    void checksTheRulesInOrder() {
        Account frozenSource = funded(Currency.PEN, "1.00");
        frozenSource.freeze(FreezeReason.BANK_ORDER, NOON);
        Account closedSource = empty(Currency.PEN);
        closedSource.close(NOON);
        Account source = funded(Currency.PEN, "1.00");
        Account closedDollars = empty(Currency.USD);
        closedDollars.close(NOON);
        Account dollars = empty(Currency.USD);
        Account target = empty(Currency.PEN);
        Account rich = funded(Currency.PEN, "9000.00");

        assertRule(AccountRule.SAME_ACCOUNT_TRANSFER, () -> transfer(closedSource, closedSource, "6000.00"));
        assertRule(AccountRule.ACCOUNT_CLOSED, () -> transfer(closedSource, dollars, "6000.00"));
        assertRule(AccountRule.ACCOUNT_FROZEN, () -> transfer(frozenSource, closedDollars, "6000.00"));
        assertRule(AccountRule.ACCOUNT_CLOSED, () -> transfer(source, closedDollars, "6000.00"));
        assertRule(AccountRule.CURRENCY_MISMATCH, () -> transfer(source, dollars, "6000.00"));
        assertRule(AccountRule.INSUFFICIENT_FUNDS, () -> transfer(source, target, "6000.00"));
        assertRule(AccountRule.DAILY_LIMIT_EXCEEDED, () -> transfer(rich, target, "6000.00"));

        assertThat(frozenSource.balance()).isEqualTo(pen("1.00"));
        assertThat(source.balance()).isEqualTo(pen("1.00"));
        assertThat(rich.balance()).isEqualTo(pen("9000.00"));
        assertThat(target.balance()).isEqualTo(pen("0.00"));
        assertThat(dollars.balance()).isEqualTo(Money.zero(Currency.USD));
    }

    @Test
    void aFrozenTargetReceivesMoney() {
        Account source = funded(Currency.PEN, "10.00");
        Account target = empty(Currency.PEN);
        target.freeze(FreezeReason.BANK_ORDER, NOON);

        transfer(source, target, "10.00");

        assertThat(target.balance()).isEqualTo(pen("10.00"));
    }

    @Test
    void eachAccountHasItsOwnLimit() {
        Account first = funded(Currency.PEN, "6000.00");
        Account second = funded(Currency.PEN, "6000.00");
        assertThat(first.holder()).isEqualTo(second.holder());

        first.withdraw(pen("5000.00"), LIMITS, NOON);
        second.withdraw(pen("5000.00"), LIMITS, NOON);

        assertThat(second.balance()).isEqualTo(pen("1000.00"));
    }

    @Test
    void rejectsInvalidAmounts() {
        Account source = funded(Currency.PEN, "10.00");

        assertThatIllegalArgumentException().isThrownBy(() -> transfer(source, empty(Currency.PEN), "0.001"));
        assertThat(source.balance()).isEqualTo(pen("10.00"));
    }

    private FundsTransfer.Result transfer(Account source, Account target, String amount) {
        return transfers.transfer(source, target, new BigDecimal(amount), LIMITS, NOON);
    }
}
