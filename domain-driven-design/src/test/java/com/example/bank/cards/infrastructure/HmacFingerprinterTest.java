package com.example.bank.cards.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.example.bank.cards.domain.CardNumber;
import java.lang.reflect.Field;
import java.util.stream.IntStream;
import javax.crypto.Mac;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

@ExtendWith(OutputCaptureExtension.class)
class HmacFingerprinterTest {

    private static final CardNumber NUMBER = new CardNumber("9999991234567893");
    private static final String TEST_KEY_FINGERPRINT =
            "2afd0646f4020c5c2e234dc391ca95feb50ef2885ec4ef57e60a6c1628435045";

    private final ApplicationContextRunner application = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(HmacFingerprinter.class);

    // Valores calculados con: printf 9999991234567893 | openssl dgst -sha256 -hmac <clave>
    @ParameterizedTest
    @CsvSource({
        "test-key, " + TEST_KEY_FINGERPRINT,
        "clave-ñ, e45a349e5ba5ebc6a4b841ee4a29793bd28a5f5923d88efa59340dbc9771745a"
    })
    void calculatesTheHmacInLowercaseHex(String key, String expected) {
        assertThat(new HmacFingerprinter(key).of(NUMBER).value()).isEqualTo(expected);
    }

    @Test
    void anotherKeyDoesNotRecognizeEarlierNumbers() {
        assertThat(new HmacFingerprinter("new-key").of(NUMBER)).isNotEqualTo(new HmacFingerprinter("old-key").of(NUMBER));
    }

    @Test
    void calculatesTheSameFingerprintFromSeveralThreads() {
        HmacFingerprinter fingerprinter = new HmacFingerprinter("test-key");

        assertThat(IntStream.range(0, 20_000).parallel().mapToObj(i -> fingerprinter.of(NUMBER).value()).distinct())
                .containsExactly(TEST_KEY_FINGERPRINT);
    }

    // El test anterior necesita varios núcleos para detectar un Mac compartido; este no.
    @Test
    void doesNotKeepAMacBetweenCalls() {
        assertThat(HmacFingerprinter.class.getDeclaredFields()).extracting(Field::getType)
                .isNotEmpty().doesNotContain(Mac.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "  "})
    void rejectsBlankKeys(String key) {
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new HmacFingerprinter(key))
                .withMessage("CARD_FINGERPRINT_KEY no puede estar vacía");
    }

    @Test
    void takesTheKeyFromTheEnvironment() {
        application.withPropertyValues("CARD_FINGERPRINT_KEY=test-key").run(context ->
                assertThat(context.getBean(HmacFingerprinter.class).of(NUMBER).value()).isEqualTo(TEST_KEY_FINGERPRINT));
    }

    // Sin definir la variable: también comprueba que la clave de application.yaml es la que se detecta.
    @Test
    void warnsWhenTheDemoKeyIsInUse(CapturedOutput output) {
        application.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(output).contains("WARN").contains("CARD_FINGERPRINT_KEY");
        });
    }

    @Test
    void doesNotWarnWithAnOwnKey(CapturedOutput output) {
        application.withPropertyValues("CARD_FINGERPRINT_KEY=test-key").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(output).doesNotContain("CARD_FINGERPRINT_KEY");
        });
    }

    @Test
    void doesNotStartWithABlankKey() {
        application.withPropertyValues("CARD_FINGERPRINT_KEY=").run(context ->
                assertThat(context).getFailure().rootCause()
                        .hasMessage("CARD_FINGERPRINT_KEY no puede estar vacía"));
    }
}
