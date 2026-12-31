package com.example.bank.accounts.domain;

import static com.example.bank.accounts.domain.AccountFixtures.assertRule;
import static com.example.bank.accounts.domain.AccountFixtures.money;
import static com.example.bank.accounts.domain.AccountFixtures.pen;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {

    @ParameterizedTest
    @CsvSource({"150,150.00", "150.5,150.50", "150.50,150.50", "0.01,0.01", "1.000,1.00",
            "999999999999.99,999999999999.99"})
    void keepsTwoDecimalsInTheAmountOfAnOperation(BigDecimal amount, BigDecimal expected) {
        assertThat(Money.forOperation(amount, Currency.PEN).amount()).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "0.00", "-0.01", "0.001", "1.234", "1000000000000"})
    void rejectsInvalidOperationsInsteadOfRounding(BigDecimal amount) {
        assertThatIllegalArgumentException().isThrownBy(() -> Money.forOperation(amount, Currency.PEN));
    }

    @ParameterizedTest
    @ValueSource(strings = {"150", "150.5", "0.01", "999999999999.99"})
    void thePatternAcceptsValidText(String text) {
        assertThat(text).matches(Money.PATTERN);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "0", "0.00", "-1", "+1", "1.234", "1.000", "1e3", "1,50", ".5",
            "5.", " 1", "1000000000000", "abc"})
    void thePatternRejectsInvalidText(String text) {
        assertThat(text).doesNotMatch(Money.PATTERN);
    }

    @Test
    void isNeverNegativeNorHasMoreThanTwoDecimals() {
        assertThatIllegalArgumentException().isThrownBy(() -> pen("-0.01"));
        assertThatIllegalArgumentException().isThrownBy(() -> pen("0.001"));
        assertThatIllegalArgumentException().isThrownBy(() -> pen("1.00").minus(pen("1.01")));
    }

    @Test
    void addsSubtractsAndCompares() {
        assertThat(pen("0.10").plus(pen("0.20"))).isEqualTo(pen("0.30"));
        assertThat(pen("1.00").minus(pen("1"))).isEqualTo(Money.zero(Currency.PEN));
        assertThat(pen("1.01").isGreaterThan(pen("1.00"))).isTrue();
        assertThat(pen("1.00").isGreaterThan(pen("1"))).isFalse();
    }

    // El tope de 12 dígitos es de una operación, no del saldo que se acumula.
    @Test
    void aSumCanExceedTheMaximumOfAnOperation() {
        assertThat(pen("999999999999.99").plus(pen("0.01")).format()).isEqualTo("1000000000000.00");
    }

    @Test
    void neverMixesCurrencies() {
        Money dollars = money("1.00", Currency.USD);

        assertRule(AccountRule.CURRENCY_MISMATCH, () -> pen("1.00").plus(dollars));
        assertRule(AccountRule.CURRENCY_MISMATCH, () -> pen("1.00").minus(dollars));
        assertRule(AccountRule.CURRENCY_MISMATCH, () -> pen("1.00").isGreaterThan(dollars));
        assertThat(pen("1.00")).isNotEqualTo(dollars);
    }

    @Test
    void formatsWithTwoDecimalsAndWithoutExponent() {
        assertThat(pen("1E+3").format()).isEqualTo("1000.00");
        assertThat(Money.zero(Currency.PEN).format()).isEqualTo("0.00");
    }
}
