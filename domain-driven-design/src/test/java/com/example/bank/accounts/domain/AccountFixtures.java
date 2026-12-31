package com.example.bank.accounts.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bank.shared.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

/** Cuentas ficticias para los tests del dominio. */
final class AccountFixtures {

    /** 12:00 en Lima. */
    static final Instant NOON = Instant.parse("2026-12-31T17:00:00Z");

    static final DailyLimitPolicy LIMITS = new DailyLimitPolicy(
            Map.of(Currency.PEN, new BigDecimal("5000.00"), Currency.USD, new BigDecimal("1500.00")),
            ZoneId.of("America/Lima"));

    static final AccountHolder ANA = new AccountHolder(UUID.randomUUID(), "Ana Pérez");

    private AccountFixtures() {
    }

    static Account empty(Currency currency) {
        return Account.open(AccountNumber.of(42), new Applicant(ANA, false), currency, NOON);
    }

    static Account funded(Currency currency, String balance) {
        Account account = empty(currency);
        account.deposit(money(balance, currency), NOON);
        return account;
    }

    static Money money(String amount, Currency currency) {
        return new Money(new BigDecimal(amount), currency);
    }

    static Money pen(String amount) {
        return money(amount, Currency.PEN);
    }

    static void assertRule(AccountRule rule, ThrowingCallable operation) {
        assertThatExceptionOfType(BusinessRuleException.class).isThrownBy(operation)
                .satisfies(e -> assertThat(e.rule()).isEqualTo(rule));
    }
}
