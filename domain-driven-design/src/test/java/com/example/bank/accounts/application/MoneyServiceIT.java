package com.example.bank.accounts.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bank.accounts.domain.AccountId;
import com.example.bank.accounts.domain.AccountRule;
import com.example.bank.accounts.domain.DailyOutflow;
import com.example.bank.accounts.domain.FundsTransfer;
import com.example.bank.accounts.domain.Movement;
import com.example.bank.accounts.domain.MovementRepository;
import com.example.bank.accounts.domain.MovementType;
import com.example.bank.shared.BusinessRule;
import com.example.bank.shared.BusinessRuleException;
import com.example.bank.shared.NotFoundException;
import com.example.bank.support.Concurrently;
import com.example.bank.support.IntegrationTest;
import com.example.bank.support.MutableClock;
import com.example.bank.support.TestAccounts;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

@IntegrationTest
class MoneyServiceIT {

    @Autowired
    MoneyService service;

    @Autowired
    AccountService accountService;

    @Autowired
    MovementRepository movements;

    @Autowired
    TestAccounts accounts;

    @Autowired
    MutableClock clock;

    @Autowired
    JdbcTemplate jdbc;

    // A mediodía en Lima: cerca de la medianoche, el límite se renovaría a mitad de un test.
    @BeforeEach
    void stopTheClock() {
        clock.setTo(Instant.parse("2026-12-31T17:00:00Z"));
    }

    @Test
    void depositsAndWithdraws() {
        UUID account = accounts.open("PEN", "0");

        Movement deposit = service.deposit(account, new BigDecimal("100"));
        Movement withdrawal = service.withdraw(account, new BigDecimal("30.50"));

        assertThat(deposit.id()).isNotNull();
        assertThat(deposit.type()).isEqualTo(MovementType.DEPOSIT);
        assertThat(deposit.balanceAfter().format()).isEqualTo("100.00");
        assertThat(withdrawal.id()).isGreaterThan(deposit.id());
        assertThat(withdrawal.type()).isEqualTo(MovementType.WITHDRAWAL);
        assertThat(withdrawal.balanceAfter().format()).isEqualTo("69.50");
        assertBalance(account, "69.50");
    }

    @Test
    void transfersBetweenAccountsWithLinkedMovements() {
        UUID source = accounts.open("PEN", "100");
        UUID target = accounts.open("PEN", "5");

        FundsTransfer.Result transfer = service.transfer(source, target, new BigDecimal("40"));

        assertThat(transfer.out().amount().format()).isEqualTo("40.00");
        assertBalance(source, "60.00");
        assertBalance(target, "45.00");
        assertThat(latest(source).type()).isEqualTo(MovementType.TRANSFER_OUT);
        assertThat(latest(target).type()).isEqualTo(MovementType.TRANSFER_IN);
        assertThat(latest(source).transferId()).isEqualTo(transfer.transferId());
        assertThat(latest(target).transferId()).isEqualTo(transfer.transferId());
    }

    @Test
    void checksTransferRulesInOrder() {
        UUID unknown = UUID.randomUUID();
        UUID frozen = accounts.open("PEN", "0");
        accountService.freeze(frozen);
        UUID closed = accounts.open("PEN", "0");
        accountService.close(closed);
        UUID pen = accounts.open("PEN", "0");
        UUID otherPen = accounts.open("PEN", "0");
        UUID usd = accounts.open("USD", "0");
        UUID rich = accounts.open("PEN", "9000");

        assertRule(AccountRule.SAME_ACCOUNT_TRANSFER, () -> transfer(unknown, unknown));
        assertNotFound(unknown, () -> transfer(unknown, closed));
        assertNotFound(unknown, () -> transfer(frozen, unknown));
        assertRule(AccountRule.ACCOUNT_FROZEN, () -> transfer(frozen, closed));
        assertRule(AccountRule.ACCOUNT_CLOSED, () -> transfer(closed, usd));
        assertRule(AccountRule.ACCOUNT_CLOSED, () -> transfer(usd, closed));
        assertRule(AccountRule.CURRENCY_MISMATCH, () -> transfer(pen, usd));
        assertRule(AccountRule.INSUFFICIENT_FUNDS, () -> transfer(pen, otherPen));
        assertRule(AccountRule.DAILY_LIMIT_EXCEEDED, () -> transfer(rich, pen));

        assertThat(movements.findByAccount(new AccountId(pen), 0, 10).items()).isEmpty();
        assertBalance(rich, "9000.00");
    }

    @Test
    void rejectsOperationsOnUnknownAccounts() {
        UUID unknown = UUID.randomUUID();

        assertNotFound(unknown, () -> service.deposit(unknown, BigDecimal.ONE));
        assertNotFound(unknown, () -> service.withdraw(unknown, BigDecimal.ONE));
    }

    @Test
    void simultaneousWithdrawalsNeverOverdrawTheAccount() throws Exception {
        UUID account = accounts.open("PEN", "100");

        List<BusinessRule> results = withdrawTenTimes(account, "20");

        assertThat(results).filteredOn(Objects::isNull).hasSize(5);
        assertThat(results).filteredOn(AccountRule.INSUFFICIENT_FUNDS::equals).hasSize(5);
        assertBalance(account, "0.00");
    }

    @Test
    void simultaneousWithdrawalsNeverExceedTheDailyLimit() throws Exception {
        UUID account = accounts.open("PEN", "20000");

        List<BusinessRule> results = withdrawTenTimes(account, "1000");

        assertThat(results).filteredOn(Objects::isNull).hasSize(5);
        assertThat(results).filteredOn(AccountRule.DAILY_LIMIT_EXCEEDED::equals).hasSize(5);
        assertBalance(account, "15000.00");
    }

    @Test
    void crossedTransfersFinishWithoutDeadlockAndKeepTheTotal() throws Exception {
        UUID one = accounts.open("USD", "1000");
        UUID two = accounts.open("USD", "1000");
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

        assertThat(Concurrently.run(tasks)).containsOnly(true);

        // 4 tareas x 25 transferencias en cada sentido: salen 300 de "one" y entran 200.
        assertBalance(one, "900.00");
        assertBalance(two, "1100.00");
    }

    @Test
    void failedCreditLeavesNoTrace() {
        UUID source = accounts.open("PEN", "100");
        UUID target = accounts.open("PEN", "0");
        service.withdraw(source, new BigDecimal("10"));
        DailyOutflow outflow = accountService.get(source).outflow();
        jdbc.execute("""
                create function accounts.reject_transfer_in() returns trigger language plpgsql as $$
                begin raise exception 'forced failure'; end $$;
                create trigger reject_transfer_in before insert on accounts.movement
                for each row when (new.type = 'TRANSFER_IN') execute function accounts.reject_transfer_in();
                """);
        try {
            assertThatExceptionOfType(DataAccessException.class)
                    .isThrownBy(() -> service.transfer(source, target, new BigDecimal("40")));
        } finally {
            jdbc.execute("drop trigger reject_transfer_in on accounts.movement;"
                    + " drop function accounts.reject_transfer_in()");
        }

        assertBalance(source, "90.00");
        assertBalance(target, "0.00");
        assertThat(accountService.get(source).outflow()).isEqualTo(outflow);
        assertThat(latest(source).type()).isEqualTo(MovementType.WITHDRAWAL);
        assertThat(movements.findByAccount(new AccountId(target), 0, 10).items()).isEmpty();
    }

    /** Devuelve, por cada retiro, null si se aceptó o la regla que lo impidió. */
    private List<BusinessRule> withdrawTenTimes(UUID account, String amount) throws Exception {
        Callable<BusinessRule> withdraw = () -> {
            try {
                service.withdraw(account, new BigDecimal(amount));
                return null;
            } catch (BusinessRuleException e) {
                return e.rule();
            }
        };
        return Concurrently.run(Collections.nCopies(10, withdraw));
    }

    private void transfer(UUID source, UUID target) {
        service.transfer(source, target, new BigDecimal("6000"));
    }

    private Movement latest(UUID accountId) {
        return movements.findByAccount(new AccountId(accountId), 0, 1).items().getFirst();
    }

    /** Comprueba el saldo y que cuadre con las entradas menos las salidas. */
    private void assertBalance(UUID accountId, String expected) {
        assertThat(accountService.get(accountId).balance().format()).isEqualTo(expected);
        assertThat(jdbc.queryForObject("""
                select coalesce(sum(case when type in ('DEPOSIT', 'TRANSFER_IN') then amount else -amount end), 0)
                from accounts.movement where account_id = ?
                """, BigDecimal.class, accountId)).isEqualByComparingTo(expected);
    }

    private static void assertRule(AccountRule rule, ThrowingCallable operation) {
        assertThatExceptionOfType(BusinessRuleException.class).isThrownBy(operation)
                .satisfies(e -> assertThat(e.rule()).isEqualTo(rule));
    }

    private static void assertNotFound(UUID id, ThrowingCallable operation) {
        assertThatExceptionOfType(NotFoundException.class).isThrownBy(operation)
                .satisfies(e -> assertThat(e.code()).isEqualTo("ACCOUNT_NOT_FOUND"))
                .withMessageContaining(id.toString());
    }
}
