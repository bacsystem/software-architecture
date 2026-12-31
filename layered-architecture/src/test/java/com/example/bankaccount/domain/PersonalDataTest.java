package com.example.bankaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Locale;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class PersonalDataTest {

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
    void checksTheFormatOfEachDocumentType(DocumentType type, String number, boolean valid) {
        assertThat(type.accepts(number)).isEqualTo(valid);
    }

    @Test
    void normalizesDocumentsWhateverTheDefaultLocale() {
        Locale original = Locale.getDefault();
        Locale.setDefault(Locale.forLanguageTag("tr-TR"));
        try {
            assertThat(PersonalData.normalizeDocument("  ci123456 ")).isEqualTo("CI123456");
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
        assertThat(PersonalData.normalizePhone(phone)).isEqualTo(expected);
        assertThat(expected.matches(PersonalData.PHONE_PATTERN)).isEqualTo(expected.startsWith("+519"));
    }

    // strip() conserva el espacio de no separación, habitual al copiar y pegar.
    @Test
    void stripsEveryKindOfSpaceFromTheEnds() {
        assertThat(PersonalData.stripSpaces("\u00a0 \t\u2007Ana\u00a0María\u202f ")).isEqualTo("Ana\u00a0María");
        assertThat(PersonalData.stripSpaces("\u00a0")).isEmpty();
        assertThat(PersonalData.normalizeDocument("\u00a0ab1234\u00a0")).isEqualTo("AB1234");
    }

    @Test
    void normalizingKeepsMissingValues() {
        assertThat(PersonalData.stripSpaces(null)).isNull();
        assertThat(PersonalData.normalizeDocument(null)).isNull();
        assertThat(PersonalData.normalizePhone(null)).isNull();
    }

    @Test
    void masksPersonalData() {
        assertThat(PersonalData.maskDocument("12345678")).isEqualTo("*****678");
        assertThat(PersonalData.maskDocument("AB1234")).isEqualTo("***234");
        assertThat(PersonalData.maskPhone("+51987654321")).isEqualTo("******321");
        assertThat(PersonalData.maskEmail("ana@example.com")).isEqualTo("a***@example.com");
        assertThat(PersonalData.maskEmail("an@example.com")).isEqualTo("a***@example.com");
        assertThat(PersonalData.maskEmail("a@example.com")).isEqualTo("***@example.com");
        assertThat(PersonalData.maskEmail("\uD83D\uDE00@example.com")).isEqualTo("***@example.com");
        assertThat(PersonalData.maskEmail("\"a@b\"@example.com")).isEqualTo("\"***@example.com");
    }
}
