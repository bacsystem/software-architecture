package com.example.bankaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class CardNumberTest {

    // Los dos últimos son números de prueba públicos: comprueban Luhn con valores externos.
    @ParameterizedTest
    @ValueSource(strings = {"9999991234567893", "4111111111111111", "5555555555554444"})
    void acceptsNumbersWithAValidCheckDigit(String value) {
        assertThatCode(() -> new CardNumber(value)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "9999991234567890", "999999123456789", "99999912345678930", "999999123456789a"})
    void rejectsInvalidNumbers(String value) {
        assertThatIllegalArgumentException().isThrownBy(() -> new CardNumber(value));
    }

    // Todos cumplen Luhn si no se comprueba el formato: 15 y 17 dígitos, '=' (vale 13 respecto de '0')
    // y un 3 arábigo-índico.
    @ParameterizedTest
    @ValueSource(strings = {"999999123456788", "09999991234567893", "999999123456789=", "999999123456789\u0663"})
    void rejectsMalformedNumbersEvenIfTheCheckDigitMatches(String value) {
        assertThatIllegalArgumentException().isThrownBy(() -> new CardNumber(value));
    }

    @Test
    void doesNotRevealTheRejectedNumber() {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new CardNumber("9999991234567890"))
                .withMessageNotContaining("999999")
                .withMessageNotContaining("7890");
    }

    @RepeatedTest(20)
    void generatesValidNumbersWithTheFictitiousPrefix() {
        CardNumber number = CardNumber.random(new SecureRandom());

        assertThat(number.value()).matches("999999[0-9]{10}");
    }

    @Test
    void generatesEveryDigitInEachRandomPosition() {
        Random random = new Random(1);
        List<String> values = Stream.generate(() -> CardNumber.random(random).value()).limit(1000).toList();

        for (int position = 6; position < 15; position++) {
            int index = position;
            assertThat(values.stream().map(value -> value.charAt(index)).distinct())
                    .as("position %d", position)
                    .hasSize(10);
        }
    }

    // Con ar-EG, String.format sin Locale produce dígitos arábigo-índicos.
    @Test
    void generatesAsciiDigitsWhateverTheDefaultLocale() {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("ar-EG"));
        try {
            assertThat(CardNumber.random(new Random(1)).value()).matches("999999[0-9]{10}");
        } finally {
            Locale.setDefault(original);
        }
    }

    @Test
    void masksTheNumber() {
        CardNumber number = new CardNumber("9999991234567893");

        assertThat(number.lastFour()).isEqualTo("7893");
        assertThat(number).hasToString("**** **** **** 7893");
        assertThat(CardNumber.mask("0042")).isEqualTo("**** **** **** 0042");
    }
}
