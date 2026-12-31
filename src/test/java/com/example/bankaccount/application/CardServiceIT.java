package com.example.bankaccount.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.AccountRepository;
import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.Card;
import com.example.bankaccount.domain.CardNotFoundException;
import com.example.bankaccount.domain.CardNumber;
import com.example.bankaccount.domain.CardRepository;
import com.example.bankaccount.domain.CardStatus;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.domain.CustomerRepository;
import com.example.bankaccount.support.IntegrationTest;
import com.example.bankaccount.support.TestCustomers;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class CardServiceIT {

    @Autowired
    CardService service;

    @Autowired
    AccountService accounts;

    @Autowired
    CustomerRepository customers;

    @Autowired
    CardRepository cards;

    @Autowired
    AccountRepository accountRepository;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Test
    void issuesACardAndReadsItBack() {
        UUID account = account();

        IssuedCard issued = service.issue(account);

        Card found = service.get(issued.card().getId());
        assertThat(found.getAccountId()).isEqualTo(account);
        assertThat(found.getHolderName()).isEqualTo("Ana Pérez");
        assertThat(found.getLastFour()).isEqualTo(issued.number().lastFour());
        assertThat(found.getStatus()).isEqualTo(CardStatus.ACTIVE);
        assertThat(found.getExpiresOn()).isEqualTo(issued.card().getExpiresOn());
        assertThat(found.getCreatedAt()).isEqualTo(issued.card().getCreatedAt());
    }

    @Test
    void neverStoresTheFullNumber() {
        IssuedCard issued = service.issue(account());

        String row = jdbc.queryForObject("select c::text from card c where id = ?", String.class,
                issued.card().getId());

        assertThat(row).contains(issued.number().lastFour()).doesNotContain(issued.number().value());
    }

    @Test
    void changingTheKeyStopsDetectingEarlierNumbers() {
        CardNumber number = new CardNumber("9999991234567893");
        assertThat(insertWithKey("old-key", number)).isEqualTo(1);

        assertThat(insertWithKey("old-key", number)).isZero();
        assertThat(insertWithKey("new-key", number)).isEqualTo(1);
    }

    @Test
    void changesAreStored() {
        UUID card = service.issue(account()).card().getId();

        assertThat(service.block(card).getStatus()).isEqualTo(CardStatus.BLOCKED);
        assertThat(service.get(card).getStatus()).isEqualTo(CardStatus.BLOCKED);
        assertThat(service.unblock(card).getStatus()).isEqualTo(CardStatus.ACTIVE);
        assertThat(service.get(card).getStatus()).isEqualTo(CardStatus.ACTIVE);
        assertThat(service.cancel(card).getStatus()).isEqualTo(CardStatus.CANCELLED);
        assertThat(service.get(card).getStatus()).isEqualTo(CardStatus.CANCELLED);
    }

    @Test
    void replacesACardOnlyAfterCancellingIt() {
        UUID account = account();
        UUID first = service.issue(account).card().getId();

        assertActiveCardExists(account);
        service.block(first);
        assertActiveCardExists(account);
        service.cancel(first);
        UUID second = service.issue(account).card().getId();

        assertThat(service.list(account)).extracting(Card::getId).containsExactly(second, first);
    }

    @Test
    void simultaneousIssuesCreateASingleCard() throws Exception {
        UUID account = account();
        CountDownLatch start = new CountDownLatch(1);
        List<Boolean> issued = new ArrayList<>();
        ExecutorService executor = Executors.newFixedThreadPool(10);
        try {
            List<Future<Boolean>> futures = new ArrayList<>();
            for (int i = 0; i < 10; i++) {
                futures.add(executor.submit(() -> {
                    start.await();
                    try {
                        service.issue(account);
                        return true;
                    } catch (BusinessRuleException e) {
                        assertThat(e.rule()).isEqualTo(Rule.ACTIVE_CARD_EXISTS);
                        return false;
                    }
                }));
            }
            start.countDown();
            for (Future<Boolean> future : futures) {
                issued.add(future.get(30, TimeUnit.SECONDS));
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(issued).filteredOn(ok -> ok).hasSize(1);
        assertThat(issued).filteredOn(ok -> !ok).hasSize(9);
        assertThat(service.list(account)).hasSize(1);
    }

    /** Otra emisión aún sin confirmar ha elegido el mismo número: solo la base de datos puede detectarlo. */
    @Test
    void usesAnotherNumberWhenASimultaneousIssueTakesTheSameOne() throws Exception {
        String repeated = UUID.randomUUID().toString();
        String free = UUID.randomUUID().toString();
        UUID first = account();
        UUID second = account();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<IssuedCard> waiting = transaction.execute(tx -> {
                serviceWithFingerprints(repeated).issue(first);
                CardService other = serviceWithFingerprints(repeated, free);
                Future<IssuedCard> submitted = executor.submit(() -> transaction.execute(tx2 -> other.issue(second)));
                await().atMost(Duration.ofSeconds(10)).until(this::someTransactionWaitsForALock);
                return submitted;
            });

            IssuedCard issued = waiting.get(30, TimeUnit.SECONDS);
            Card stored = service.get(issued.card().getId());
            assertThat(stored.getNumberFingerprint()).isEqualTo(free);
            assertThat(stored.getLastFour()).isEqualTo(issued.number().lastFour());
        } finally {
            executor.shutdownNow();
        }
        assertThat(service.list(first)).extracting(Card::getNumberFingerprint).containsExactly(repeated);
        assertThat(service.list(second)).hasSize(1);
    }

    @Test
    void statusChangesCannotReviveACardBeingCancelled() throws Exception {
        UUID active = service.issue(account()).card().getId();
        assertRejectedAfterConcurrentCancellation(active, () -> service.block(active));

        UUID blocked = service.issue(account()).card().getId();
        service.block(blocked);
        assertRejectedAfterConcurrentCancellation(blocked, () -> service.unblock(blocked));
    }

    @Test
    void rejectsUnknownAccountsAndCards() {
        UUID unknown = UUID.randomUUID();

        assertThatExceptionOfType(AccountNotFoundException.class).isThrownBy(() -> service.issue(unknown));
        assertThatExceptionOfType(AccountNotFoundException.class).isThrownBy(() -> service.list(unknown));
        assertThatExceptionOfType(CardNotFoundException.class).isThrownBy(() -> service.get(unknown));
        assertThatExceptionOfType(CardNotFoundException.class).isThrownBy(() -> service.block(unknown));
        assertThatExceptionOfType(CardNotFoundException.class).isThrownBy(() -> service.unblock(unknown));
        assertThatExceptionOfType(CardNotFoundException.class).isThrownBy(() -> service.cancel(unknown));
    }

    private int insertWithKey(String key, CardNumber number) {
        Account account = accounts.get(account());
        Card card = new Card(account, number, new CardFingerprint(key).of(number), account.getCreatedAt());
        return new TransactionTemplate(transactionManager).execute(tx -> cards.insertIfAbsent(card));
    }

    private CardService serviceWithFingerprints(String first, String... next) {
        CardFingerprint fingerprint = mock();
        given(fingerprint.of(any())).willReturn(first, next);
        return new CardService(accountRepository, cards, fingerprint);
    }

    private UUID account() {
        UUID customer = customers.save(TestCustomers.customer("Ana", "Pérez")).getId();
        return accounts.open(customer, Currency.PEN).getId();
    }

    private void assertActiveCardExists(UUID account) {
        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> service.issue(account))
                .satisfies(e -> assertThat(e.rule()).isEqualTo(Rule.ACTIVE_CARD_EXISTS));
    }

    private void assertRejectedAfterConcurrentCancellation(UUID card, Callable<Card> change) throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Card> waiting = new TransactionTemplate(transactionManager).execute(tx -> {
                jdbc.update("update card set status = 'CANCELLED' where id = ?", card);
                Future<Card> submitted = executor.submit(change);
                await().atMost(Duration.ofSeconds(10)).until(this::someTransactionWaitsForALock);
                return submitted;
            });

            assertThatExceptionOfType(ExecutionException.class)
                    .isThrownBy(() -> waiting.get(30, TimeUnit.SECONDS))
                    .havingCause()
                    .isInstanceOfSatisfying(BusinessRuleException.class,
                            e -> assertThat(e.rule()).isEqualTo(Rule.CARD_CANCELLED));
        } finally {
            executor.shutdownNow();
        }
        assertThat(service.get(card).getStatus()).isEqualTo(CardStatus.CANCELLED);
    }

    private boolean someTransactionWaitsForALock() {
        return jdbc.queryForObject("select exists (select 1 from pg_locks where not granted)", Boolean.class);
    }
}
