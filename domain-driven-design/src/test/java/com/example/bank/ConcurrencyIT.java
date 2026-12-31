package com.example.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bank.accounts.application.AccountService;
import com.example.bank.accounts.application.MoneyService;
import com.example.bank.accounts.domain.AccountRule;
import com.example.bank.accounts.domain.AccountStatus;
import com.example.bank.accounts.domain.Currency;
import com.example.bank.cards.application.CardService;
import com.example.bank.cards.domain.BlockReason;
import com.example.bank.cards.domain.CardRule;
import com.example.bank.cards.domain.CardStatus;
import com.example.bank.customers.application.CustomerService;
import com.example.bank.customers.domain.ContactDetails;
import com.example.bank.customers.domain.CustomerStatus;
import com.example.bank.customers.domain.EmailAddress;
import com.example.bank.customers.domain.PhoneNumber;
import com.example.bank.shared.BusinessRule;
import com.example.bank.shared.BusinessRuleException;
import com.example.bank.support.Concurrently;
import com.example.bank.support.IntegrationTest;
import com.example.bank.support.LockWatcher;
import com.example.bank.support.MutableClock;
import com.example.bank.support.TestAccounts;
import com.example.bank.support.TestCustomers;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Operaciones simultáneas de contextos distintos. Las de un solo contexto se prueban en el suyo. */
@IntegrationTest
class ConcurrencyIT {

    private static final Instant MIDNIGHT_IN_LIMA = Instant.parse("2027-01-01T05:00:00Z");

    @Autowired
    CustomerService customerService;

    @Autowired
    AccountService accountService;

    @Autowired
    MoneyService money;

    @Autowired
    CardService cards;

    @Autowired
    TestCustomers customers;

    @Autowired
    TestAccounts accounts;

    @Autowired
    LockWatcher locks;

    @Autowired
    MutableClock clock;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    JdbcTemplate jdbc;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @AfterEach
    void stopTheThread() {
        executor.shutdownNow();
    }

    @Test
    void anAccountOpenedJustBeforeTheSuspensionIsFrozen() throws Exception {
        UUID customer = customers.register();

        finish(whileUncommitted(
                () -> accountService.open(customer, Currency.PEN),
                () -> customerService.suspend(customer)));

        assertThat(accountService.listByHolder(customer)).singleElement()
                .satisfies(account -> assertThat(account.status()).isEqualTo(AccountStatus.FROZEN));
    }

    @Test
    void noAccountIsOpenedRightAfterTheSuspension() {
        UUID customer = customers.register();

        assertRejected(AccountRule.CUSTOMER_SUSPENDED, whileUncommitted(
                () -> customerService.suspend(customer),
                () -> accountService.open(customer, Currency.PEN)));

        assertThat(accountService.listByHolder(customer)).isEmpty();
    }

    @Test
    void aCardIssuedJustBeforeTheFreezeIsBlocked() throws Exception {
        UUID account = accounts.open("PEN", "0");

        finish(whileUncommitted(() -> cards.issue(account), () -> accountService.freeze(account)));

        assertThat(cards.list(account)).singleElement()
                .satisfies(card -> assertThat(card.blockReasons()).containsExactly(BlockReason.ACCOUNT_FROZEN));
    }

    @Test
    void noCardIsIssuedRightAfterTheFreeze() {
        UUID account = accounts.open("PEN", "0");

        assertRejected(CardRule.ACCOUNT_FROZEN,
                whileUncommitted(() -> accountService.freeze(account), () -> cards.issue(account)));

        assertThat(cards.list(account)).isEmpty();
    }

    @Test
    void aCardIssuedJustBeforeTheClosureIsCancelled() throws Exception {
        UUID account = accounts.open("PEN", "0");

        finish(whileUncommitted(() -> cards.issue(account), () -> accountService.close(account)));

        assertThat(cards.list(account)).singleElement()
                .satisfies(card -> assertThat(card.status()).isEqualTo(CardStatus.CANCELLED));
    }

    @Test
    void noCardIsIssuedRightAfterTheClosure() {
        UUID account = accounts.open("PEN", "0");

        assertRejected(CardRule.ACCOUNT_CLOSED,
                whileUncommitted(() -> accountService.close(account), () -> cards.issue(account)));

        assertThat(cards.list(account)).isEmpty();
    }

    @Test
    void changingTheContactDoesNotUndoTheSuspension() throws Exception {
        UUID customer = customers.register();
        ContactDetails contact =
                new ContactDetails(new PhoneNumber("+51911222333"), new EmailAddress("nueva@example.com"));

        finish(whileUncommitted(
                () -> customerService.suspend(customer),
                () -> customerService.changeContact(customer, contact)));

        assertThat(customerService.get(customer).status()).isEqualTo(CustomerStatus.SUSPENDED);
        assertThat(customerService.get(customer).contact()).isEqualTo(contact);
    }

    @Test
    void unblockingACardDoesNotUndoTheFreeze() throws Exception {
        UUID account = accounts.open("PEN", "0");
        UUID card = blockedCardOf(account);

        finish(whileUncommitted(() -> accountService.freeze(account), () -> cards.unblock(card)));

        assertThat(cards.get(card).blockReasons()).containsExactly(BlockReason.ACCOUNT_FROZEN);
    }

    @Test
    void freezingDoesNotUndoTheUnblocking() throws Exception {
        UUID account = accounts.open("PEN", "0");
        UUID card = blockedCardOf(account);

        finish(whileUncommitted(() -> cards.unblock(card), () -> accountService.freeze(account)));

        assertThat(cards.get(card).blockReasons()).containsExactly(BlockReason.ACCOUNT_FROZEN);
    }

    @Test
    void noMoneyLeavesRightAfterTheFreeze() {
        UUID account = accounts.open("PEN", "10.00");

        assertRejected(AccountRule.ACCOUNT_FROZEN, whileUncommitted(
                () -> accountService.freeze(account),
                () -> money.withdraw(account, BigDecimal.ONE)));

        assertBalance(account, "10.00");
    }

    @Test
    void suspendingKeepsAnUncommittedDeposit() throws Exception {
        UUID customer = customers.register();
        UUID account = accounts.openFor(customer, "PEN", "10.00");

        finish(whileUncommitted(
                () -> money.deposit(account, BigDecimal.TEN),
                () -> customerService.suspend(customer)));

        assertBalance(account, "20.00");
        assertThat(accountService.get(account).status()).isEqualTo(AccountStatus.FROZEN);
    }

    /** Una operación que espera hasta después de medianoche pertenece al día nuevo. */
    @Test
    void theTimeIsTakenAfterWaiting() throws Exception {
        UUID account = accounts.open("PEN", "100.00");
        UUID target = accounts.open("PEN", "0");
        UUID empty = accounts.open("PEN", "0");

        assertThat(finishAfterMidnight(account, () -> money.deposit(account, BigDecimal.ONE)).createdAt())
                .isEqualTo(MIDNIGHT_IN_LIMA);
        assertThat(finishAfterMidnight(account, () -> money.withdraw(account, BigDecimal.ONE)).createdAt())
                .isEqualTo(MIDNIGHT_IN_LIMA);
        assertThat(accountService.get(account).outflow().day()).isEqualTo("2027-01-01");
        assertThat(finishAfterMidnight(account, () -> money.transfer(account, target, BigDecimal.ONE)).out()
                .createdAt()).isEqualTo(MIDNIGHT_IN_LIMA);
        assertThat(finishAfterMidnight(account, () -> cards.issue(account)).card().createdAt())
                .isEqualTo(MIDNIGHT_IN_LIMA);
        assertThat(finishAfterMidnight(empty, () -> accountService.close(empty)).closedAt())
                .isEqualTo(MIDNIGHT_IN_LIMA);
    }

    private <T> T finishAfterMidnight(UUID account, Callable<T> operation) throws Exception {
        clock.setTo(MIDNIGHT_IN_LIMA.minusSeconds(1));
        return finish(transaction.execute(status -> {
            jdbc.queryForList("select id from accounts.account where id = ? for update", account);
            Future<T> waiting = executor.submit(operation);
            locks.awaitBlockedTransaction();
            clock.setTo(MIDNIGHT_IN_LIMA);
            return waiting;
        }));
    }

    /**
     * Los ids son fijos porque Java y PostgreSQL ordenan estos dos al revés: bloquear en un orden al transferir y en
     * otro al suspender produciría interbloqueos.
     */
    @Test
    void suspendingDuringTransfersNeverDeadlocks() throws Exception {
        UUID customer = customers.register();
        UUID one = insertAccount("10000000-0000-4000-8000-0000000000aa", customer);
        UUID two = insertAccount("f0000000-0000-4000-8000-0000000000aa", customer);
        money.deposit(one, new BigDecimal("1000"));
        money.deposit(two, new BigDecimal("1000"));
        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            UUID source = i % 2 == 0 ? one : two;
            UUID target = i % 2 == 0 ? two : one;
            tasks.add(() -> repeat(() -> transferUnlessFrozen(source, target)));
        }
        tasks.add(() -> repeat(() -> {
            customerService.suspend(customer);
            customerService.reactivate(customer);
        }));

        Concurrently.run(tasks);

        BigDecimal total = balance(one).add(balance(two));
        assertThat(total).isEqualByComparingTo("2000.00");
        assertBalance(one, balance(one).toPlainString());
        assertBalance(two, balance(two).toPlainString());
        assertThat(accountService.get(one).status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(accountService.get(two).status()).isEqualTo(AccountStatus.ACTIVE);
    }

    /**
     * Ejecuta first sin confirmar, lanza second en otro hilo, espera a que se quede esperando un bloqueo y confirma
     * first. Así second siempre llega en medio, sin depender del azar.
     */
    private <T> Future<T> whileUncommitted(Runnable first, Callable<T> second) {
        return transaction.execute(status -> {
            first.run();
            Future<T> waiting = executor.submit(second);
            locks.awaitBlockedTransaction();
            return waiting;
        });
    }

    private static <T> T finish(Future<T> operation) throws Exception {
        return operation.get(30, TimeUnit.SECONDS);
    }

    private static void assertRejected(BusinessRule rule, Future<?> operation) {
        assertThatExceptionOfType(ExecutionException.class).isThrownBy(() -> finish(operation))
                .havingCause()
                .isInstanceOfSatisfying(BusinessRuleException.class, e -> assertThat(e.rule()).isEqualTo(rule));
    }

    private UUID blockedCardOf(UUID account) {
        UUID card = cards.issue(account).card().id().value();
        cards.block(card);
        return card;
    }

    private static Void repeat(Runnable action) {
        for (int i = 0; i < 25; i++) {
            action.run();
        }
        return null;
    }

    private void transferUnlessFrozen(UUID source, UUID target) {
        try {
            money.transfer(source, target, BigDecimal.ONE);
        } catch (BusinessRuleException e) {
            assertThat(e.rule()).isEqualTo(AccountRule.ACCOUNT_FROZEN);
        }
    }

    private UUID insertAccount(String id, UUID customer) {
        jdbc.update("""
                insert into accounts.account (id, account_number, holder_id, holder_name, currency, balance,
                                              outflow_day, outflow_amount, created_at)
                values (?::uuid, lpad(nextval('accounts.account_number_seq')::text, 14, '0'), ?, 'Ana Pérez', 'PEN', 0,
                        date '1970-01-01', 0, now())
                """, id, customer);
        return UUID.fromString(id);
    }

    private BigDecimal balance(UUID account) {
        return accountService.get(account).balance().amount();
    }

    /** Comprueba el saldo y que cuadre con las entradas menos las salidas. */
    private void assertBalance(UUID account, String expected) {
        assertThat(balance(account)).isEqualByComparingTo(expected);
        assertThat(jdbc.queryForObject("""
                select coalesce(sum(case when type in ('DEPOSIT', 'TRANSFER_IN') then amount else -amount end), 0)
                from accounts.movement where account_id = ?
                """, BigDecimal.class, account)).isEqualByComparingTo(expected);
    }
}
