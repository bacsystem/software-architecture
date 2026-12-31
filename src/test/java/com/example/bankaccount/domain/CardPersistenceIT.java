package com.example.bankaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bankaccount.support.IntegrationTest;
import com.example.bankaccount.support.TestCustomers;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class CardPersistenceIT {

    private static final Instant NOW = Instant.parse("2026-12-27T15:04:05Z");
    private static final CardNumber NUMBER = new CardNumber("9999991234567893");

    @Autowired
    CardRepository cards;

    @Autowired
    AccountRepository accounts;

    @Autowired
    CustomerRepository customers;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    private Account account;

    @BeforeEach
    void createAccount() {
        account = openAccount("Ana", "Pérez");
    }

    @Test
    void storesTheCardAndItsStatusChanges() {
        String fingerprint = fingerprint();
        UUID id = cards.save(new Card(account, NUMBER, fingerprint, NOW)).getId();

        Card stored = cards.findById(id).orElseThrow();
        assertThat(stored.getAccountId()).isEqualTo(account.getId());
        assertThat(stored.getHolderName()).isEqualTo("Ana Pérez");
        assertThat(stored.getLastFour()).isEqualTo("7893");
        assertThat(stored.getNumberFingerprint()).isEqualTo(fingerprint);
        assertThat(stored.getExpiresOn()).isEqualTo(LocalDate.of(2031, 12, 31));
        assertThat(stored.getStatus()).isEqualTo(CardStatus.ACTIVE);
        assertThat(stored.getCreatedAt()).isEqualTo(NOW);

        stored.block();
        cards.save(stored);

        assertThat(cards.findById(id).orElseThrow().getStatus()).isEqualTo(CardStatus.BLOCKED);
    }

    @Test
    void findByIdForUpdateLocksTheRowUntilTheTransactionEnds() {
        UUID id = cards.save(new Card(account, NUMBER, fingerprint(), NOW)).getId();

        new TransactionTemplate(transactionManager).executeWithoutResult(tx -> {
            assertThat(cards.findByIdForUpdate(id)).isPresent();
            assertThat(lockableFromAnotherTransaction(id)).isEmpty();
        });

        assertThat(lockableFromAnotherTransaction(id)).containsExactly(id);
    }

    @Test
    void findsWhetherTheAccountHasAnOpenCard() {
        cards.save(new Card(otherAccount(), NUMBER, fingerprint(), NOW));
        assertThat(hasOpenCard()).isFalse();

        Card card = cards.save(new Card(account, NUMBER, fingerprint(), NOW));
        assertThat(hasOpenCard()).isTrue();

        card.cancel();
        cards.save(card);
        assertThat(hasOpenCard()).isFalse();
    }

    @Test
    void insertsTheCardUnlessItsFingerprintExists() {
        Card card = new Card(account, NUMBER, fingerprint(), NOW);
        Card repeated = new Card(otherAccount(), NUMBER, card.getNumberFingerprint(), NOW);

        assertThat(insertIfAbsent(card)).isEqualTo(1);
        assertThat(insertIfAbsent(repeated)).isZero();

        assertThat(cards.findById(card.getId()).orElseThrow()).usingRecursiveComparison().isEqualTo(card);
        assertThat(cards.findById(repeated.getId())).isEmpty();
    }

    @Test
    void listsTheCardsOfTheAccountNewestFirst() {
        UUID middle = cancelledCardOf(account, NOW);
        UUID newest = cancelledCardOf(account, NOW.plusSeconds(1));
        UUID oldest = cancelledCardOf(account, NOW.minusSeconds(1));
        cancelledCardOf(otherAccount(), NOW);

        assertThat(cards.findByAccountIdOrderByCreatedAtDescIdDesc(account.getId()))
                .extracting(Card::getId)
                .containsExactly(newest, middle, oldest);
    }

    @Test
    void ordersCardsCreatedAtTheSameTimeById() {
        List<UUID> ids = Stream.generate(() -> cancelledCardOf(account, NOW)).limit(8)
                // PostgreSQL ordena los UUID como texto; UUID.compareTo, con signo.
                .sorted(Comparator.comparing(UUID::toString).reversed()).toList();

        assertThat(cards.findByAccountIdOrderByCreatedAtDescIdDesc(account.getId()))
                .extracting(Card::getId).containsExactlyElementsOf(ids);
    }

    @ParameterizedTest
    @MethodSource
    void onlyTheStatusCanChange(String field, Object value) {
        Card card = cards.save(new Card(account, NUMBER, fingerprint(), NOW));
        Object original = ReflectionTestUtils.getField(card, field);

        ReflectionTestUtils.setField(card, field, value);
        card.block();
        cards.save(card);

        Card stored = cards.findById(card.getId()).orElseThrow();
        assertThat(stored.getStatus()).isEqualTo(CardStatus.BLOCKED);
        assertThat(ReflectionTestUtils.getField(stored, field)).isEqualTo(original).isNotEqualTo(value);
    }

    static Stream<Arguments> onlyTheStatusCanChange() {
        return Stream.of(
                Arguments.of("accountId", UUID.randomUUID()),
                Arguments.of("holderName", "Luis Soto"),
                Arguments.of("lastFour", "0000"),
                Arguments.of("numberFingerprint", "changed"),
                Arguments.of("expiresOn", LocalDate.of(2040, 1, 31)),
                Arguments.of("createdAt", NOW.plusSeconds(1)));
    }

    private List<UUID> lockableFromAnotherTransaction(UUID id) {
        TransactionTemplate separate = new TransactionTemplate(transactionManager);
        separate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return separate.execute(tx -> jdbc.queryForList(
                "select id from card where id = ? for update skip locked", UUID.class, id));
    }

    private int insertIfAbsent(Card card) {
        return new TransactionTemplate(transactionManager).execute(tx -> cards.insertIfAbsent(card));
    }

    private boolean hasOpenCard() {
        return cards.existsByAccountIdAndStatusNot(account.getId(), CardStatus.CANCELLED);
    }

    private Account otherAccount() {
        return openAccount("Luis", "Soto");
    }

    private Account openAccount(String firstNames, String lastNames) {
        Customer customer = customers.save(TestCustomers.customer(firstNames, lastNames));
        return accounts.save(new Account(accounts.nextAccountNumber(), customer, Currency.PEN, NOW));
    }

    private UUID cancelledCardOf(Account owner, Instant createdAt) {
        Card card = new Card(owner, NUMBER, fingerprint(), createdAt);
        card.cancel();
        return cards.save(card).getId();
    }

    private static String fingerprint() {
        return UUID.randomUUID().toString();
    }
}
