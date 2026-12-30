package com.example.bankaccount.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.AccountRepository;
import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.domain.Customer;
import com.example.bankaccount.domain.CustomerRepository;
import com.example.bankaccount.domain.Movement;
import com.example.bankaccount.domain.MovementRepository;
import com.example.bankaccount.domain.MovementType;
import com.example.bankaccount.support.IntegrationTest;
import com.example.bankaccount.support.TestCustomers;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class MoneyServiceIT {

    @Autowired
    MoneyService service;

    @Autowired
    AccountRepository accounts;

    @Autowired
    CustomerRepository customers;

    @Autowired
    MovementRepository movements;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void depositsAndWithdraws() {
        UUID account = account(Currency.PEN, "0");

        Movement deposit = service.deposit(account, new BigDecimal("100"));
        Movement withdrawal = service.withdraw(account, new BigDecimal("30.50"));

        assertThat(deposit.getType()).isEqualTo(MovementType.DEPOSIT);
        assertThat(deposit.getBalanceAfter()).isEqualTo("100.00");
        assertThat(withdrawal.getType()).isEqualTo(MovementType.WITHDRAWAL);
        assertThat(withdrawal.getBalanceAfter()).isEqualTo("69.50");
        assertBalance(account, "69.50");
    }

    @Test
    void transfersBetweenAccountsWithLinkedMovements() {
        UUID source = account(Currency.PEN, "100");
        UUID target = account(Currency.PEN, "5");

        Transfer transfer = service.transfer(source, target, new BigDecimal("40"));

        assertThat(transfer.amount()).isEqualTo("40.00");
        assertThat(transfer.currency()).isEqualTo(Currency.PEN);
        assertBalance(source, "60.00");
        assertBalance(target, "45.00");
        assertThat(latest(source).getType()).isEqualTo(MovementType.TRANSFER_OUT);
        assertThat(latest(target).getType()).isEqualTo(MovementType.TRANSFER_IN);
        assertThat(latest(source).getTransferId()).isEqualTo(transfer.transferId());
        assertThat(latest(target).getTransferId()).isEqualTo(transfer.transferId());
    }

    @Test
    void checksTransferRulesInOrder() {
        UUID pen = account(Currency.PEN, "0");
        UUID usd = account(Currency.USD, "0");
        UUID otherPen = account(Currency.PEN, "0");
        UUID unknown = UUID.randomUUID();
        BigDecimal amount = new BigDecimal("1");

        assertRule(Rule.SAME_ACCOUNT_TRANSFER, () -> service.transfer(unknown, unknown, amount));
        assertThatExceptionOfType(AccountNotFoundException.class)
                .isThrownBy(() -> service.transfer(unknown, pen, amount));
        assertThatExceptionOfType(AccountNotFoundException.class)
                .isThrownBy(() -> service.transfer(pen, unknown, amount));
        assertRule(Rule.CURRENCY_MISMATCH, () -> service.transfer(pen, usd, amount));
        assertRule(Rule.INSUFFICIENT_FUNDS, () -> service.transfer(pen, otherPen, amount));
        assertThat(movements.findByAccountIdOrderByIdDesc(pen, PageRequest.of(0, 10))).isEmpty();
    }

    @Test
    void rejectsOperationsOnUnknownAccounts() {
        UUID unknown = UUID.randomUUID();

        assertThatExceptionOfType(AccountNotFoundException.class)
                .isThrownBy(() -> service.deposit(unknown, BigDecimal.ONE));
        assertThatExceptionOfType(AccountNotFoundException.class)
                .isThrownBy(() -> service.withdraw(unknown, BigDecimal.ONE));
    }

    @Test
    void simultaneousWithdrawalsNeverOverdrawTheAccount() throws Exception {
        UUID account = account(Currency.PEN, "100");
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> {
                try {
                    service.withdraw(account, new BigDecimal("20"));
                    return true;
                } catch (BusinessRuleException e) {
                    assertThat(e.rule()).isEqualTo(Rule.INSUFFICIENT_FUNDS);
                    return false;
                }
            });
        }

        List<Boolean> accepted = runTogether(tasks);

        assertThat(accepted).filteredOn(ok -> ok).hasSize(5);
        assertThat(accepted).filteredOn(ok -> !ok).hasSize(5);
        assertBalance(account, "0.00");
    }

    @Test
    void crossedTransfersFinishWithoutDeadlockAndKeepTheTotal() throws Exception {
        UUID one = account(Currency.USD, "1000");
        UUID two = account(Currency.USD, "1000");
        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            UUID source = i % 2 == 0 ? one : two;
            UUID target = i % 2 == 0 ? two : one;
            BigDecimal amount = new BigDecimal(i % 2 == 0 ? "3" : "2");
            tasks.add(() -> {
                for (int j = 0; j < 25; j++) {
                    service.transfer(source, target, amount);
                }
                return true;
            });
        }

        assertThat(runTogether(tasks)).containsOnly(true);

        // 4 tareas x 25 transferencias en cada sentido: salen 300 de "one" y entran 200.
        assertBalance(one, "900.00");
        assertBalance(two, "1100.00");
    }

    @Test
    void failedCreditLeavesNoTrace() {
        UUID source = account(Currency.PEN, "100");
        UUID target = account(Currency.PEN, "0");
        jdbc.execute("""
                create function reject_transfer_in() returns trigger language plpgsql as $$
                begin raise exception 'forced failure'; end $$;
                create trigger reject_transfer_in before insert on movement
                for each row when (new.type = 'TRANSFER_IN') execute function reject_transfer_in();
                """);
        try {
            assertThatExceptionOfType(DataAccessException.class)
                    .isThrownBy(() -> service.transfer(source, target, new BigDecimal("40")));
        } finally {
            jdbc.execute("drop trigger reject_transfer_in on movement; drop function reject_transfer_in()");
        }

        assertBalance(source, "100.00");
        assertBalance(target, "0.00");
        assertThat(latest(source).getType()).isEqualTo(MovementType.DEPOSIT);
        assertThat(movements.findByAccountIdOrderByIdDesc(target, PageRequest.of(0, 10))).isEmpty();
    }

    private UUID account(Currency currency, String initialDeposit) {
        Customer customer = customers.save(TestCustomers.customer("Ana", "Pérez"));
        UUID id = accounts.save(new Account(accounts.nextAccountNumber(), customer, currency, Instant.now()))
                .getId();
        BigDecimal amount = new BigDecimal(initialDeposit);
        if (amount.signum() > 0) {
            service.deposit(id, amount);
        }
        return id;
    }

    private Movement latest(UUID accountId) {
        return movements.findByAccountIdOrderByIdDesc(accountId, PageRequest.of(0, 1)).getContent().getFirst();
    }

    /** Comprueba el saldo y que cuadre con las entradas menos las salidas. */
    private void assertBalance(UUID accountId, String expected) {
        assertThat(accounts.findById(accountId).orElseThrow().getBalance()).isEqualTo(expected);
        assertThat(jdbc.queryForObject("""
                select coalesce(sum(case when type in ('DEPOSIT', 'TRANSFER_IN') then amount else -amount end), 0)
                from movement where account_id = ?
                """, BigDecimal.class, accountId)).isEqualByComparingTo(expected);
    }

    private static void assertRule(Rule rule, Runnable operation) {
        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(operation::run)
                .satisfies(e -> assertThat(e.rule()).isEqualTo(rule));
    }

    private static <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }
}
