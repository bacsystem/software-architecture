package com.example.bank.cards.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.example.bank.accounts.application.AccountService;
import com.example.bank.cards.domain.Card;
import com.example.bank.cards.domain.CardFingerprint;
import com.example.bank.cards.domain.CardRepository;
import com.example.bank.cards.domain.CardRule;
import com.example.bank.cards.domain.CardStatus;
import com.example.bank.shared.BusinessRule;
import com.example.bank.shared.BusinessRuleException;
import com.example.bank.shared.NotFoundException;
import com.example.bank.shared.spring.SystemTime;
import com.example.bank.support.Concurrently;
import com.example.bank.support.IntegrationTest;
import com.example.bank.support.LockWatcher;
import com.example.bank.support.TestAccounts;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class CardServiceIT {

    @Autowired
    CardService service;

    @Autowired
    CardAccounts cardAccounts;

    @Autowired
    CardRepository cards;

    @Autowired
    SystemTime time;

    @Autowired
    AccountService accountService;

    @Autowired
    TestAccounts accounts;

    @Autowired
    LockWatcher locks;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate transaction;

    @Test
    void issuesACardAndReadsItBack() {
        UUID account = account();

        IssuedCard issued = service.issue(account);

        Card found = service.get(id(issued));
        assertThat(found.accountId()).isEqualTo(account);
        assertThat(found.holderName().value()).isEqualTo("Ana Pérez");
        assertThat(found.lastFour()).isEqualTo(issued.number().lastFour());
        assertThat(found.status()).isEqualTo(CardStatus.ACTIVE);
        assertThat(found.expiresOn()).isEqualTo(issued.card().expiresOn());
        assertThat(found.createdAt()).isEqualTo(issued.card().createdAt());
    }

    @Test
    void neverStoresTheFullNumber() {
        IssuedCard issued = service.issue(account());

        String row = jdbc.queryForObject("select c::text from cards.card c where id = ?", String.class, id(issued));

        assertThat(row).contains(issued.number().lastFour()).doesNotContain(issued.number().value());
    }

    @Test
    void changesAreStored() {
        UUID card = id(service.issue(account()));

        assertThat(service.block(card).status()).isEqualTo(CardStatus.BLOCKED);
        assertThat(service.get(card).status()).isEqualTo(CardStatus.BLOCKED);
        assertThat(service.unblock(card).status()).isEqualTo(CardStatus.ACTIVE);
        assertThat(service.get(card).status()).isEqualTo(CardStatus.ACTIVE);
        assertThat(service.cancel(card).status()).isEqualTo(CardStatus.CANCELLED);
        assertThat(service.get(card).status()).isEqualTo(CardStatus.CANCELLED);
    }

    @Test
    void replacesACardOnlyAfterCancellingIt() {
        UUID account = account();
        UUID first = id(service.issue(account));

        assertRule(CardRule.ACTIVE_CARD_EXISTS, () -> service.issue(account));
        service.block(first);
        assertRule(CardRule.ACTIVE_CARD_EXISTS, () -> service.issue(account));
        service.cancel(first);
        UUID second = id(service.issue(account));

        assertThat(service.list(account)).extracting(card -> card.id().value()).containsExactly(second, first);
    }

    @Test
    void issuesOnlyForActiveAccounts() {
        UUID frozen = account();
        accountService.freeze(frozen);
        UUID closed = account();
        accountService.close(closed);

        assertRule(CardRule.ACCOUNT_FROZEN, () -> service.issue(frozen));
        assertRule(CardRule.ACCOUNT_CLOSED, () -> service.issue(closed));

        assertThat(service.list(frozen)).isEmpty();
        assertThat(service.list(closed)).isEmpty();
    }

    @Test
    void checksTheAccountBeforeItsCards() {
        UUID account = account();
        service.issue(account);
        accountService.freeze(account);

        assertRule(CardRule.ACCOUNT_FROZEN, () -> service.issue(account));
    }

    @Test
    void simultaneousIssuesCreateASingleCard() throws Exception {
        UUID account = account();
        Callable<BusinessRule> issue = () -> {
            try {
                service.issue(account);
                return null;
            } catch (BusinessRuleException e) {
                return e.rule();
            }
        };

        List<BusinessRule> results = Concurrently.run(Collections.nCopies(10, issue));

        assertThat(results).filteredOn(Objects::isNull).hasSize(1);
        assertThat(results).filteredOn(CardRule.ACTIVE_CARD_EXISTS::equals).hasSize(9);
        assertThat(service.list(account)).hasSize(1);
    }

    /** Otra emisión aún sin confirmar ha elegido el mismo número: solo la base de datos puede detectarlo. */
    @Test
    void usesAnotherNumberWhenASimultaneousIssueTakesTheSameOne() throws Exception {
        String repeated = UUID.randomUUID().toString();
        String free = UUID.randomUUID().toString();
        UUID first = account();
        UUID second = account();
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<IssuedCard> waiting = transaction.execute(tx -> {
                serviceWithFingerprints(repeated).issue(first);
                CardService other = serviceWithFingerprints(repeated, free);
                Future<IssuedCard> submitted = executor.submit(() -> transaction.execute(tx2 -> other.issue(second)));
                locks.awaitBlockedTransaction();
                return submitted;
            });

            IssuedCard issued = waiting.get(30, TimeUnit.SECONDS);
            Card stored = service.get(id(issued));
            assertThat(stored.fingerprint().value()).isEqualTo(free);
            assertThat(stored.lastFour()).isEqualTo(issued.number().lastFour());
        } finally {
            executor.shutdownNow();
        }
        assertThat(service.list(first)).extracting(card -> card.fingerprint().value()).containsExactly(repeated);
        assertThat(service.list(second)).hasSize(1);
    }

    @Test
    void changesCannotReviveACardBeingCancelled() throws Exception {
        UUID active = id(service.issue(account()));
        assertRejectedAfterConcurrentCancellation(active, () -> service.block(active));

        UUID blocked = id(service.issue(account()));
        service.block(blocked);
        assertRejectedAfterConcurrentCancellation(blocked, () -> service.unblock(blocked));
    }

    @Test
    void rejectsUnknownAccountsAndCards() {
        UUID unknown = UUID.randomUUID();

        assertNotFound("ACCOUNT_NOT_FOUND", () -> service.issue(unknown));
        assertNotFound("ACCOUNT_NOT_FOUND", () -> service.list(unknown));
        assertNotFound("CARD_NOT_FOUND", () -> service.get(unknown));
        assertNotFound("CARD_NOT_FOUND", () -> service.block(unknown));
        assertNotFound("CARD_NOT_FOUND", () -> service.unblock(unknown));
        assertNotFound("CARD_NOT_FOUND", () -> service.cancel(unknown));
    }

    private CardService serviceWithFingerprints(String... values) {
        Fingerprinter fingerprinter = mock();
        List<CardFingerprint> pending = new ArrayList<>();
        for (String value : values) {
            pending.add(new CardFingerprint(value));
        }
        given(fingerprinter.of(any())).willAnswer(call -> pending.removeFirst());
        return new CardService(cardAccounts, cards, fingerprinter, time);
    }

    private UUID account() {
        return accounts.open("PEN", "0");
    }

    private static UUID id(IssuedCard issued) {
        return issued.card().id().value();
    }

    private void assertRejectedAfterConcurrentCancellation(UUID card, Callable<Card> change) throws Exception {
        ExecutorService executor = Executors.newSingleThreadExecutor();
        try {
            Future<Card> waiting = transaction.execute(tx -> {
                jdbc.update("update cards.card set cancelled_at = now(), block_reasons = '{}' where id = ?", card);
                Future<Card> submitted = executor.submit(change);
                locks.awaitBlockedTransaction();
                return submitted;
            });

            assertThatExceptionOfType(ExecutionException.class)
                    .isThrownBy(() -> waiting.get(30, TimeUnit.SECONDS))
                    .havingCause()
                    .isInstanceOfSatisfying(BusinessRuleException.class,
                            e -> assertThat(e.rule()).isEqualTo(CardRule.CARD_CANCELLED));
        } finally {
            executor.shutdownNow();
        }
        assertThat(service.get(card).status()).isEqualTo(CardStatus.CANCELLED);
    }

    private static void assertRule(CardRule rule, ThrowingCallable operation) {
        assertThatExceptionOfType(BusinessRuleException.class).isThrownBy(operation)
                .satisfies(e -> assertThat(e.rule()).isEqualTo(rule));
    }

    private static void assertNotFound(String code, ThrowingCallable operation) {
        assertThatExceptionOfType(NotFoundException.class).isThrownBy(operation)
                .satisfies(e -> assertThat(e.code()).isEqualTo(code));
    }
}
