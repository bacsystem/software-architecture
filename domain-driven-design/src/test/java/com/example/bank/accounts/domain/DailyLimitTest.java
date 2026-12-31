package com.example.bank.accounts.domain;

import static com.example.bank.accounts.domain.AccountFixtures.LIMITS;
import static com.example.bank.accounts.domain.AccountFixtures.NOON;
import static com.example.bank.accounts.domain.AccountFixtures.assertRule;
import static com.example.bank.accounts.domain.AccountFixtures.funded;
import static com.example.bank.accounts.domain.AccountFixtures.money;
import static com.example.bank.accounts.domain.AccountFixtures.pen;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class DailyLimitTest {

    private static final ZoneId LIMA = ZoneId.of("America/Lima");

    @ParameterizedTest
    @CsvSource({"PEN, 5000.00", "USD, 1500.00"})
    void allowsExactlyTheLimit(Currency currency, String limit) {
        Account account = funded(currency, "10000.00");

        account.withdraw(money(limit, currency), LIMITS, NOON);

        assertRule(AccountRule.DAILY_LIMIT_EXCEEDED, () -> account.withdraw(money("0.01", currency), LIMITS, NOON));
        assertThat(account.balance()).isEqualTo(money("10000.00", currency).minus(money(limit, currency)));
    }

    // Medianoche en Lima, al cambiar de día, de mes y de año.
    @ParameterizedTest
    @CsvSource({
        "2026-12-31T04:59:59.999Z, 2026-12-31T05:00:00Z",
        "2026-11-01T04:59:59.999Z, 2026-11-01T05:00:00Z",
        "2027-01-01T04:59:59.999Z, 2027-01-01T05:00:00Z"})
    void startsAgainAtMidnightInLima(Instant before, Instant midnight) {
        Account account = funded(Currency.PEN, "10000.00");
        account.withdraw(pen("5000.00"), LIMITS, before.minusSeconds(60));
        assertRule(AccountRule.DAILY_LIMIT_EXCEEDED, () -> account.withdraw(pen("0.01"), LIMITS, before));

        account.withdraw(pen("5000.00"), LIMITS, midnight);

        assertThat(account.balance()).isEqualTo(pen("0.00"));
    }

    @Test
    void aClockThatGoesBackDoesNotStartAgain() {
        Account account = funded(Currency.PEN, "10000.00");
        account.withdraw(pen("5000.00"), LIMITS, NOON);

        assertRule(AccountRule.DAILY_LIMIT_EXCEEDED,
                () -> account.withdraw(pen("0.01"), LIMITS, NOON.minus(1, ChronoUnit.DAYS)));
    }

    @Test
    void onlyAcceptedOutflowsCount() {
        Account account = funded(Currency.PEN, "6000.00");
        assertRule(AccountRule.INSUFFICIENT_FUNDS, () -> account.withdraw(pen("6000.01"), LIMITS, NOON));
        account.deposit(pen("4000.00"), NOON);
        assertRule(AccountRule.DAILY_LIMIT_EXCEEDED, () -> account.withdraw(pen("5000.01"), LIMITS, NOON));

        account.withdraw(pen("5000.00"), LIMITS, NOON);

        assertThat(account.balance()).isEqualTo(pen("5000.00"));
    }

    @Test
    void comparesTodaysOutflowWithTheCurrentLimit() {
        Account account = funded(Currency.PEN, "10000.00");
        account.withdraw(pen("3000.00"), LIMITS, NOON);
        DailyLimitPolicy lower = new DailyLimitPolicy(
                Map.of(Currency.PEN, new BigDecimal("2000.00"), Currency.USD, BigDecimal.ONE), LIMA);

        assertRule(AccountRule.DAILY_LIMIT_EXCEEDED, () -> account.withdraw(pen("0.01"), lower, NOON));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "0.001", "1000000000000"})
    void rejectsInvalidLimits(BigDecimal limit) {
        assertThatIllegalArgumentException().isThrownBy(
                () -> new DailyLimitPolicy(Map.of(Currency.PEN, limit, Currency.USD, BigDecimal.ONE), LIMA));
    }

    @Test
    void needsALimitForEveryCurrency() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new DailyLimitPolicy(Map.of(Currency.PEN, BigDecimal.ONE), LIMA));
    }
}
