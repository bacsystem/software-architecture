package com.example.bank.customers.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.Locale;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

/** Los objetos de valor nacen válidos o no nacen. */
class CustomerValuesTest {

    @ParameterizedTest
    @CsvSource({
        "DNI,      00000001,      true",
        "DNI,      1234567,       false",
        "DNI,      123456789,     false",
        "DNI,      1234567A,      false",
        "DNI,      1234567\u0663, false",
        "CE,       00123456A,     true",
        "CE,       12345678,      false",
        "CE,       ABCDEFGHIJKL,  true",
        "CE,       ABCDEFGHIJKLM, false",
        "PASSPORT, AB1234,        true",
        "PASSPORT, AB123,         false",
        "PASSPORT, ABCDEFGHIJKL,  true",
        "PASSPORT, ABCDEFGHIJKLM, false",
        "PASSPORT, AB-1234,       false"})
    void theDocumentMatchesItsType(DocumentType type, String number, boolean valid) {
        if (valid) {
            assertThat(new IdentityDocument(type, number).number()).isEqualTo(number);
        } else {
            assertRejectedWithoutRevealing(number, () -> new IdentityDocument(type, number));
        }
    }

    @Test
    void normalizesDocumentsWhateverTheDefaultLocale() {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            assertThat(IdentityDocument.normalize("  ci123456 ")).isEqualTo("CI123456");
        } finally {
            Locale.setDefault(original);
        }
    }

    @ParameterizedTest
    @CsvSource({
        "987654321,         +51987654321",
        "' 987 654-321 ',   +51987654321",
        "+51 987 654 321,   +51987654321",
        "\u00a0987\u00a0654321, +51987654321",
        "887654321,         887654321",
        "98765432,          98765432",
        "+1987654321,       +1987654321"})
    void normalizesPhonesAndLeavesInvalidOnesForValidation(String phone, String expected) {
        assertThat(PhoneNumber.normalize(phone)).isEqualTo(expected);
        assertThat(PhoneNumber.isValid(expected)).isEqualTo(expected.startsWith("+519"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"+51887654321", "987654321", "+519876543210"})
    void rejectsInvalidPhones(String phone) {
        assertRejectedWithoutRevealing(phone, () -> new PhoneNumber(phone));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "ana", "a\u0001b@example.com", "\ud800ana@example.com"})
    void rejectsInvalidEmails(String email) {
        assertThatIllegalArgumentException().isThrownBy(() -> new EmailAddress(email))
                .withMessage("Correo no válido");
    }

    @Test
    void limitsTheLengthOfEmails() {
        String domain = "@example.com";
        assertThat(new EmailAddress("a".repeat(254 - domain.length()) + domain).value()).hasSize(254);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new EmailAddress("a".repeat(255 - domain.length()) + domain));
    }

    @Test
    void limitsAndRequiresNames() {
        assertThat(new FullName("a".repeat(50), "b".repeat(60)).lastNames()).hasSize(60);
        assertThatIllegalArgumentException().isThrownBy(() -> new FullName("a".repeat(51), "Pérez"));
        assertThatIllegalArgumentException().isThrownBy(() -> new FullName("Ana", "b".repeat(61)));
        assertThatIllegalArgumentException().isThrownBy(() -> new FullName(" ", "Pérez"));
        assertThatIllegalArgumentException().isThrownBy(() -> new FullName("Ana", "\u200b"));
        assertThatIllegalArgumentException().isThrownBy(() -> new FullName("Ana\nX", "Pérez"));
        assertThatIllegalArgumentException().isThrownBy(() -> new FullName(null, "Pérez"));
    }

    @Test
    void joinsTheNames() {
        assertThat(new FullName("Ana María", "Pérez Soto").value()).isEqualTo("Ana María Pérez Soto");
    }

    // strip() conserva el espacio de no separación, habitual al copiar y pegar.
    @Test
    void stripsEveryKindOfSpaceFromTheEnds() {
        assertThat(FullName.normalize("\u00a0 \t\u2007Ana\u00a0María\u202f ")).isEqualTo("Ana\u00a0María");
        assertThat(EmailAddress.normalize("\u00a0")).isEmpty();
        assertThat(IdentityDocument.normalize("\u00a0ab1234\u00a0")).isEqualTo("AB1234");
    }

    @Test
    void normalizingKeepsMissingValues() {
        assertThat(FullName.normalize(null)).isNull();
        assertThat(EmailAddress.normalize(null)).isNull();
        assertThat(IdentityDocument.normalize(null)).isNull();
        assertThat(PhoneNumber.normalize(null)).isNull();
    }

    @Test
    void masksPersonalData() {
        assertThat(new IdentityDocument(DocumentType.DNI, "12345678").masked()).isEqualTo("*****678");
        assertThat(new IdentityDocument(DocumentType.PASSPORT, "AB1234").masked()).isEqualTo("***234");
        assertThat(new PhoneNumber("+51987654321").masked()).isEqualTo("******321");
        assertThat(new EmailAddress("ana@example.com").masked()).isEqualTo("a***@example.com");
        assertThat(new EmailAddress("an@example.com").masked()).isEqualTo("a***@example.com");
        assertThat(new EmailAddress("a@example.com").masked()).isEqualTo("***@example.com");
        assertThat(new EmailAddress("\uD83D\uDE00@example.com").masked()).isEqualTo("***@example.com");
        assertThat(new EmailAddress("\"a@b\"@example.com").masked()).isEqualTo("\"***@example.com");
    }

    private static void assertRejectedWithoutRevealing(String value, ThrowingCallable creation) {
        assertThatIllegalArgumentException().isThrownBy(creation)
                .satisfies(e -> assertThat(e.getMessage()).doesNotContain(value));
    }
}
