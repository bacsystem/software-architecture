package com.example.bank.accounts.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bank.accounts.domain.Account;
import com.example.bank.accounts.domain.AccountHolder;
import com.example.bank.accounts.domain.AccountNumber;
import com.example.bank.accounts.domain.AccountRule;
import com.example.bank.accounts.domain.Applicant;
import com.example.bank.accounts.domain.Currency;
import com.example.bank.accounts.domain.DailyLimitPolicy;
import com.example.bank.accounts.domain.Money;
import com.example.bank.shared.BusinessRuleException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class DailyLimitConfigurationTest {

    private static final Instant NOON = Instant.parse("2026-12-31T17:00:00Z");

    private final ApplicationContextRunner application = new ApplicationContextRunner()
            .withUserConfiguration(AccountsConfiguration.class)
            .withPropertyValues("accounts.daily-limit.USD=1500.00");

    @Test
    void appliesTheConfiguredLimit() {
        application.withPropertyValues("accounts.daily-limit.PEN=100.00").run(context -> {
            DailyLimitPolicy limits = context.getBean(DailyLimitPolicy.class);
            Account account = Account.open(AccountNumber.of(1),
                    new Applicant(new AccountHolder(UUID.randomUUID(), "Ana Pérez"), false), Currency.PEN, NOON);
            account.deposit(pen("200.00"), NOON);

            account.withdraw(pen("100.00"), limits, NOON);

            assertThatExceptionOfType(BusinessRuleException.class)
                    .isThrownBy(() -> account.withdraw(pen("0.01"), limits, NOON))
                    .satisfies(e -> assertThat(e.rule()).isEqualTo(AccountRule.DAILY_LIMIT_EXCEEDED));
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "abc"})
    void doesNotStartWithAnInvalidLimit(String limit) {
        application.withPropertyValues("accounts.daily-limit.PEN=" + limit)
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void doesNotStartWithoutTheLimitOfACurrency() {
        application.run(context -> assertThat(context).hasFailed());
    }

    private static Money pen(String amount) {
        return new Money(new BigDecimal(amount), Currency.PEN);
    }
}
