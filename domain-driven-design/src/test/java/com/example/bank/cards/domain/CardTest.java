package com.example.bank.cards.domain;

import static com.example.bank.cards.domain.BlockReason.ACCOUNT_FROZEN;
import static com.example.bank.cards.domain.BlockReason.CARDHOLDER_REQUEST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bank.shared.BusinessRuleException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class CardTest {

    private static final Instant NOW = Instant.parse("2026-12-31T15:04:05Z");
    private static final CardNumber NUMBER = new CardNumber("9999991234567893");

    @Test
    void startsActiveKeepingOnlyTheLastDigits() {
        Card card = issuedAt(NOW);

        assertState(card, CardStatus.ACTIVE);
        assertThat(card.isOpen()).isTrue();
        assertThat(card.holderName().value()).isEqualTo("Ana Pérez");
        assertThat(card.lastFour()).isEqualTo("7893");
        assertThat(card.fingerprint().value()).isEqualTo("fingerprint");
    }

    @ParameterizedTest
    @CsvSource({"FROZEN, ACCOUNT_FROZEN", "CLOSED, ACCOUNT_CLOSED"})
    void isOnlyIssuedForActiveAccounts(LinkedAccount.Status status, CardRule rule) {
        LinkedAccount account = account(status);

        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> Card.issue(account, NUMBER, new CardFingerprint("fingerprint"), NOW))
                .satisfies(e -> assertThat(e.rule()).isEqualTo(rule));
    }

    // La segunda fila es 31 de enero en Lima, pero ya 1 de febrero en UTC.
    @ParameterizedTest
    @CsvSource({
            "2026-12-27T15:04:05Z,2031-12-31",
            "2027-02-01T03:00:00Z,2032-02-29",
            "2028-02-29T12:00:00Z,2033-02-28"})
    void expiresAtTheEndOfTheMonthFiveYearsLaterInUtc(Instant issuedAt, LocalDate expected) {
        assertThat(issuedAt(issuedAt).expiresOn().value()).isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(BlockReason.class)
    void theFirstReasonBlocksTheCard(BlockReason reason) {
        assertState(blocked(reason), CardStatus.BLOCKED, reason);
    }

    @Test
    void repeatingAReasonChangesNothing() {
        assertState(blocked(CARDHOLDER_REQUEST, CARDHOLDER_REQUEST), CardStatus.BLOCKED, CARDHOLDER_REQUEST);
    }

    @Test
    void reasonsCoexist() {
        assertState(blocked(CARDHOLDER_REQUEST, ACCOUNT_FROZEN), CardStatus.BLOCKED,
                CARDHOLDER_REQUEST, ACCOUNT_FROZEN);
    }

    @Test
    void staysBlockedWhileAReasonRemains() {
        Card card = blocked(CARDHOLDER_REQUEST, ACCOUNT_FROZEN);

        card.unblock(ACCOUNT_FROZEN);

        assertState(card, CardStatus.BLOCKED, CARDHOLDER_REQUEST);
    }

    @Test
    void removingAnAbsentReasonChangesNothing() {
        Card card = blocked(ACCOUNT_FROZEN);

        card.unblock(CARDHOLDER_REQUEST);

        assertState(card, CardStatus.BLOCKED, ACCOUNT_FROZEN);
    }

    @ParameterizedTest
    @EnumSource(BlockReason.class)
    void removingTheLastReasonActivatesTheCard(BlockReason reason) {
        Card card = blocked(reason);

        card.unblock(reason);

        assertState(card, CardStatus.ACTIVE);
    }

    @Test
    void cancellingIsFinalAndForgetsTheReasons() {
        Card card = blocked(CARDHOLDER_REQUEST, ACCOUNT_FROZEN);

        card.cancel(NOW);
        card.cancel(NOW.plusSeconds(1));

        assertState(card, CardStatus.CANCELLED);
        assertThat(card.isOpen()).isFalse();
        assertThat(card.cancelledAt()).isEqualTo(NOW);
        assertCancelled(() -> card.block(CARDHOLDER_REQUEST));
        assertCancelled(() -> card.unblock(CARDHOLDER_REQUEST));
        assertState(card, CardStatus.CANCELLED);
    }

    @Test
    void neverPrintsTheHolder() {
        assertThat(issuedAt(NOW) + " " + issuedAt(NOW).holderName()).doesNotContain("Pérez");
    }

    private static Card issuedAt(Instant at) {
        return Card.issue(account(LinkedAccount.Status.ACTIVE), NUMBER, new CardFingerprint("fingerprint"), at);
    }

    private static LinkedAccount account(LinkedAccount.Status status) {
        return new LinkedAccount(UUID.randomUUID(), new CardholderName("Ana Pérez"), status);
    }

    private static Card blocked(BlockReason... reasons) {
        Card card = issuedAt(NOW);
        for (BlockReason reason : reasons) {
            card.block(reason);
        }
        return card;
    }

    private static void assertState(Card card, CardStatus status, BlockReason... reasons) {
        assertThat(card.status()).isEqualTo(status);
        assertThat(card.blockReasons()).containsExactlyInAnyOrder(reasons);
    }

    private static void assertCancelled(Runnable action) {
        assertThatExceptionOfType(BusinessRuleException.class).isThrownBy(action::run)
                .satisfies(e -> assertThat(e.rule()).isEqualTo(CardRule.CARD_CANCELLED));
    }
}
