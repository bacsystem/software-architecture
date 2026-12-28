package com.example.bankaccount.domain;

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
    @CsvSource({"150,150.00", "150.5,150.50", "150.50,150.50", "0.01,0.01",
            "999999999999.99,999999999999.99"})
    void parsesValidAmountsWithTwoDecimals(String text, String expected) {
        assertThat(Money.parse(text)).isEqualTo(new BigDecimal(expected));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", " ", "0", "0.00", "-1", "+1", "1.234", "1.000", "1e3", "1,50", ".5",
            "5.", " 1", "1000000000000", "abc"})
    void rejectsInvalidText(String text) {
        assertThatIllegalArgumentException().isThrownBy(() -> Money.parse(text));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"0", "-0.01", "0.001", "1000000000000"})
    void rejectsInvalidNumbersInsteadOfRounding(BigDecimal amount) {
        assertThatIllegalArgumentException().isThrownBy(() -> Money.requireValid(amount));
    }

    @Test
    void formatsWithTwoDecimalsAndWithoutExponent() {
        assertThat(Money.format(new BigDecimal("1E+3"))).isEqualTo("1000.00");
        assertThat(Money.format(BigDecimal.ZERO)).isEqualTo("0.00");
    }
}
