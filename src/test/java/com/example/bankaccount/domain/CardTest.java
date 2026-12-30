package com.example.bankaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.support.TestCustomers;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class CardTest {

    private static final CardNumber NUMBER = new CardNumber("9999991234567893");

    @Test
    void startsActiveWithTheHolderOfTheAccount() {
        Card card = issuedAt("2026-12-27T15:04:05Z");

        assertThat(card.getStatus()).isEqualTo(CardStatus.ACTIVE);
        assertThat(card.getHolderName()).isEqualTo("Ana Pérez");
        assertThat(card.getLastFour()).isEqualTo("7893");
        assertThat(card.getNumberFingerprint()).isEqualTo("fingerprint");
    }

    // La segunda fila es 31 de enero en Lima, pero ya 1 de febrero en UTC.
    @ParameterizedTest
    @CsvSource({
            "2026-12-27T15:04:05Z,2031-12-31",
            "2027-02-01T03:00:00Z,2032-02-29",
            "2028-02-29T12:00:00Z,2033-02-28"})
    void expiresAtTheEndOfTheMonthFiveYearsLaterInUtc(String issuedAt, LocalDate expected) {
        assertThat(issuedAt(issuedAt).getExpiresOn()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({
            "ACTIVE,block,BLOCKED",
            "ACTIVE,unblock,ACTIVE",
            "ACTIVE,cancel,CANCELLED",
            "BLOCKED,block,BLOCKED",
            "BLOCKED,unblock,ACTIVE",
            "BLOCKED,cancel,CANCELLED",
            "CANCELLED,cancel,CANCELLED"})
    void changesStatus(CardStatus from, String action, CardStatus expected) {
        Card card = withStatus(from);

        apply(card, action);

        assertThat(card.getStatus()).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource({"block", "unblock"})
    void cancelledCardsCannotBeBlockedOrUnblocked(String action) {
        Card card = withStatus(CardStatus.CANCELLED);

        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> apply(card, action))
                .satisfies(e -> assertThat(e.rule()).isEqualTo(Rule.CARD_CANCELLED));
        assertThat(card.getStatus()).isEqualTo(CardStatus.CANCELLED);
    }

    private static void apply(Card card, String action) {
        switch (action) {
            case "block" -> card.block();
            case "unblock" -> card.unblock();
            case "cancel" -> card.cancel();
            default -> throw new IllegalArgumentException(action);
        }
    }

    private static Card withStatus(CardStatus status) {
        Card card = issuedAt("2026-12-27T15:04:05Z");
        switch (status) {
            case ACTIVE -> { }
            case BLOCKED -> card.block();
            case CANCELLED -> card.cancel();
        }
        return card;
    }

    private static Card issuedAt(String instant) {
        Instant at = Instant.parse(instant);
        Account account = new Account(1, TestCustomers.customer("Ana", "Pérez"), Currency.PEN, at);
        return new Card(account, NUMBER, "fingerprint", at);
    }
}
