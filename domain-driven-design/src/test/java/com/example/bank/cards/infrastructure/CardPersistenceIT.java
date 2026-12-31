package com.example.bank.cards.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bank.cards.domain.BlockReason;
import com.example.bank.cards.domain.Card;
import com.example.bank.cards.domain.CardFingerprint;
import com.example.bank.cards.domain.CardId;
import com.example.bank.cards.domain.CardNumber;
import com.example.bank.cards.domain.CardRepository;
import com.example.bank.cards.domain.CardStatus;
import com.example.bank.cards.domain.CardholderName;
import com.example.bank.cards.domain.ExpirationDate;
import com.example.bank.cards.domain.LinkedAccount;
import com.example.bank.support.IntegrationTest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class CardPersistenceIT {

    private static final Instant NOW = Instant.parse("2026-12-31T15:04:05.123456Z");
    private static final CardNumber NUMBER = new CardNumber("9999991234567893");

    @Autowired
    CardRepository cards;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Autowired
    TransactionTemplate transaction;

    private final UUID account = UUID.randomUUID();

    @Test
    void keepsEveryFieldInARoundTrip() {
        Card card = add(card(account, NOW));
        assertStored(card);

        card.block(BlockReason.CARDHOLDER_REQUEST);
        card.block(BlockReason.ACCOUNT_FROZEN);
        save(card);
        assertStored(card);

        card.cancel(NOW);
        save(card);
        assertStored(card);
        assertThat(cards.find(card.id())).get().extracting(Card::status).isEqualTo(CardStatus.CANCELLED);
    }

    @Test
    void onlyTheStatusCanChange() {
        Card original = add(card(account, NOW));

        save(Card.restore(original.id(), UUID.randomUUID(), new CardholderName("Luis Soto"), "0000", fingerprint(),
                new ExpirationDate(LocalDate.of(2040, 1, 31)), Set.of(BlockReason.CARDHOLDER_REQUEST), null,
                NOW.plusSeconds(1)));

        original.block(BlockReason.CARDHOLDER_REQUEST);
        assertStored(original);
    }

    @Test
    void doesNotAddACardWhoseFingerprintExists() {
        Card card = card(account, NOW);
        Card repeated = Card.issue(linked(UUID.randomUUID(), "Luis Soto"), NUMBER, card.fingerprint(), NOW);

        assertThat(transaction.<Boolean>execute(tx -> cards.add(card))).isTrue();
        assertThat(transaction.<Boolean>execute(tx -> cards.add(repeated))).isFalse();

        assertStored(card);
        assertThat(cards.find(repeated.id())).isEmpty();
    }

    @Test
    void lockReservesTheCardUntilTheTransactionEnds() {
        CardId id = add(card(account, NOW)).id();

        transaction.executeWithoutResult(tx -> {
            assertThat(cards.lock(id)).isPresent();
            assertThat(lockableFromAnotherTransaction(id)).isEmpty();
        });
        transaction.executeWithoutResult(tx -> {
            assertThat(cards.lockOpenOf(account)).get().extracting(Card::id).isEqualTo(id);
            assertThat(lockableFromAnotherTransaction(id)).isEmpty();
        });

        assertThat(lockableFromAnotherTransaction(id)).containsExactly(id.value());
    }

    @Test
    void findsTheOpenCardOfTheAccount() {
        add(card(UUID.randomUUID(), NOW));
        assertThat(cards.hasOpenCard(account)).isFalse();

        Card card = add(card(account, NOW));
        assertThat(cards.hasOpenCard(account)).isTrue();

        card.cancel(NOW);
        save(card);
        assertThat(cards.hasOpenCard(account)).isFalse();
        transaction.executeWithoutResult(tx -> assertThat(cards.lockOpenOf(account)).isEmpty());
    }

    @Test
    void listsTheCardsOfTheAccountNewestFirst() {
        CardId middle = addCancelled(NOW);
        CardId newest = addCancelled(NOW.plusSeconds(1));
        CardId oldest = addCancelled(NOW.minusSeconds(1));
        add(card(UUID.randomUUID(), NOW));

        assertThat(cards.findByAccount(account)).extracting(Card::id).containsExactly(newest, middle, oldest);
    }

    @Test
    void ordersCardsCreatedAtTheSameTimeById() {
        List<UUID> ids = Stream.generate(() -> addCancelled(NOW).value()).limit(8)
                // PostgreSQL ordena los UUID como texto; UUID.compareTo, con signo.
                .sorted(Comparator.comparing(UUID::toString).reversed()).toList();

        assertThat(cards.findByAccount(account)).extracting(card -> card.id().value())
                .containsExactlyElementsOf(ids);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{ACCOUNT_FROZEN}"})
    void allowsOneOpenCardPerAccount(String reasons) {
        insert(account, "1234", "{}", true, fingerprint().value());
        insert(account, "1234", "{}", true, fingerprint().value());
        insert(account, "1234", reasons, false, fingerprint().value());

        assertThat(jdbc.queryForObject("select count(*) from cards.card where account_id = ?", Integer.class,
                account)).isEqualTo(3);
        assertRejected("1234", "{}", false);
        assertRejected("1234", "{CARDHOLDER_REQUEST}", false);
    }

    @ParameterizedTest
    @CsvSource({
        "123,  {},                   false",
        "12a4, {},                   false",
        "1234, {OTHER},              false",
        "1234, {CARDHOLDER_REQUEST}, true"})
    void rejectsInvalidRows(String lastFour, String reasons, boolean cancelled) {
        assertRejected(lastFour, reasons, cancelled);
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "account_id", "holder_name", "last_four", "number_fingerprint", "expires_on",
            "block_reasons", "created_at"})
    void requiresEveryColumnButTheCancellation(String column) {
        add(card(account, NOW));

        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> jdbc.update("update cards.card set " + column + " = null where account_id = ?",
                        account))
                .withMessageContaining("not-null constraint");
    }

    @ParameterizedTest
    @CsvSource({"holder_name, 120", "number_fingerprint, 64"})
    void limitsTheLengthOfTexts(String column, int length) {
        add(card(account, NOW));
        String update = "update cards.card set " + column + " = ? where account_id = ?";

        assertThat(jdbc.update(update, "x".repeat(length), account)).isEqualTo(1);
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> jdbc.update(update, "x".repeat(length + 1), account))
                .withMessageContaining("character varying(" + length + ")");
    }

    private Card add(Card card) {
        assertThat(transaction.<Boolean>execute(tx -> cards.add(card))).isTrue();
        return card;
    }

    private void save(Card card) {
        transaction.executeWithoutResult(tx -> cards.save(card));
    }

    private CardId addCancelled(Instant createdAt) {
        Card card = add(card(account, createdAt));
        card.cancel(createdAt);
        save(card);
        return card.id();
    }

    private void assertStored(Card expected) {
        assertThat(cards.find(expected.id())).get().usingRecursiveComparison().isEqualTo(expected);
    }

    private List<UUID> lockableFromAnotherTransaction(CardId id) {
        TransactionTemplate separate = new TransactionTemplate(transactionManager);
        separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return separate.execute(tx -> jdbc.queryForList(
                "select id from cards.card where id = ? for update skip locked", UUID.class, id.value()));
    }

    private static Card card(UUID account, Instant createdAt) {
        return Card.issue(linked(account, "Ana Pérez"), NUMBER, fingerprint(), createdAt);
    }

    private static LinkedAccount linked(UUID account, String holderName) {
        return new LinkedAccount(account, new CardholderName(holderName), LinkedAccount.Status.ACTIVE);
    }

    private static CardFingerprint fingerprint() {
        return new CardFingerprint(UUID.randomUUID().toString());
    }

    private void assertRejected(String lastFour, String reasons, boolean cancelled) {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insert(account, lastFour, reasons, cancelled, fingerprint().value()));
    }

    private void insert(UUID account, String lastFour, String reasons, boolean cancelled, String fingerprint) {
        jdbc.update("""
                insert into cards.card (id, account_id, holder_name, last_four, number_fingerprint, expires_on,
                                        block_reasons, cancelled_at, created_at)
                values (gen_random_uuid(), ?, 'Ana', ?, ?, date '2031-12-31', ?::varchar[],
                        case when ? then now() end, now())
                """, account, lastFour, fingerprint, reasons, cancelled);
    }
}
