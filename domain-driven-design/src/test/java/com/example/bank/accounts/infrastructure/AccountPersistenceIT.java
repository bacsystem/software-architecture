package com.example.bank.accounts.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bank.accounts.domain.Account;
import com.example.bank.accounts.domain.AccountHolder;
import com.example.bank.accounts.domain.AccountId;
import com.example.bank.accounts.domain.AccountNumber;
import com.example.bank.accounts.domain.AccountRepository;
import com.example.bank.accounts.domain.AccountStatus;
import com.example.bank.accounts.domain.Applicant;
import com.example.bank.accounts.domain.Currency;
import com.example.bank.accounts.domain.DailyOutflow;
import com.example.bank.accounts.domain.FreezeReason;
import com.example.bank.accounts.domain.Money;
import com.example.bank.accounts.domain.Movement;
import com.example.bank.accounts.domain.MovementRepository;
import com.example.bank.support.IntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
class AccountPersistenceIT {

    private static final Instant NOW = Instant.parse("2026-12-31T15:04:05.123456Z");
    private static final AccountHolder ANA = new AccountHolder(UUID.randomUUID(), "Ana Pérez");
    private static final DailyOutflow OUTFLOW = new DailyOutflow(LocalDate.of(2026, 12, 31), usd("7.50"));

    @Autowired
    AccountRepository accounts;

    @Autowired
    MovementRepository movements;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void keepsEveryFieldOfAFrozenAccount() {
        Account account = account(UUID.randomUUID(), usd("12.30"), OUTFLOW, Set.of(FreezeReason.values()), null);

        add(account);

        assertStored(account);
    }

    @Test
    void keepsEveryFieldOfAClosedAccount() {
        Account account = account(UUID.randomUUID(), usd("0"), OUTFLOW, Set.of(), NOW);

        add(account);

        assertStored(account);
        assertThat(accounts.find(account.id())).get().extracting(Account::status).isEqualTo(AccountStatus.CLOSED);
    }

    @Test
    void savesTheChanges() {
        Account account = account(UUID.randomUUID(), usd("12.30"), OUTFLOW, Set.of(FreezeReason.BANK_ORDER), null);
        add(account);

        Account changed = transaction.execute(status -> {
            Account stored = accounts.lock(account.id()).orElseThrow();
            stored.deposit(usd("1.00"), NOW);
            stored.freeze(FreezeReason.HOLDER_SUSPENDED, NOW);
            stored.unfreeze(FreezeReason.BANK_ORDER, NOW);
            accounts.save(stored);
            return stored;
        });

        assertThat(changed.freezeReasons()).containsExactly(FreezeReason.HOLDER_SUSPENDED);
        assertStored(changed);
    }

    @Test
    void givesConsecutiveNumbers() {
        long first = Long.parseLong(accounts.nextNumber().value());

        assertThat(accounts.nextNumber()).isEqualTo(AccountNumber.of(first + 1));
    }

    // Java ordena f... antes que 1...; mezclar su orden con el de PostgreSQL permitiría interbloqueos.
    @Test
    void locksInTheOrderOfTheDatabase() {
        AccountId one = new AccountId(UUID.fromString("10000000-0000-4000-8000-000000000001"));
        AccountId last = new AccountId(UUID.fromString("f0000000-0000-4000-8000-000000000001"));
        assertThat(last.value()).isLessThan(one.value());
        AccountHolder holder = new AccountHolder(UUID.randomUUID(), "Ana Pérez");
        for (AccountId id : List.of(last, one)) {
            add(Account.restore(id, accounts.nextNumber(), holder, usd("0"), DailyOutflow.none(Currency.USD),
                    Set.of(), null, NOW));
        }

        transaction.executeWithoutResult(status -> {
            assertThat(accounts.lockAll(List.of(last, one))).extracting(Account::id).containsExactly(one, last);
            assertThat(accounts.lockOpenByHolder(holder.customerId())).extracting(Account::id)
                    .containsExactly(one, last);
        });
    }

    @Test
    void locksOnlyTheOpenAccountsOfTheHolder() {
        AccountHolder holder = new AccountHolder(UUID.randomUUID(), "Ana Pérez");
        Account open = Account.open(accounts.nextNumber(), new Applicant(holder, false), Currency.PEN, NOW);
        Account closed = Account.open(accounts.nextNumber(), new Applicant(holder, false), Currency.PEN, NOW);
        closed.close(NOW);
        add(open);
        add(closed);

        List<Account> locked = transaction.execute(status -> accounts.lockOpenByHolder(holder.customerId()));

        assertThat(locked).extracting(Account::id).containsExactly(open.id());
        assertThat(accounts.findByHolder(holder.customerId())).hasSize(2);
    }

    @Test
    void returnsMovementsNewestFirstByPages() {
        Account account = account(UUID.randomUUID(), usd("0"), OUTFLOW, Set.of(), null);
        add(account);
        List<Long> ids = transaction.execute(status -> List.of(
                movements.add(account.deposit(usd("10"), NOW)).id(),
                movements.add(account.deposit(usd("4"), NOW)).id(),
                movements.add(account.deposit(usd("1"), NOW)).id()));

        MovementRepository.Page first = movements.findByAccount(account.id(), 0, 2);
        MovementRepository.Page second = movements.findByAccount(account.id(), 1, 2);

        assertThat(first.items()).extracting(Movement::id).containsExactly(ids.get(2), ids.get(1));
        assertThat(first.totalItems()).isEqualTo(3);
        assertThat(second.page()).isEqualTo(1);
        assertThat(second.items()).singleElement().satisfies(oldest -> {
            assertThat(oldest.id()).isEqualTo(ids.getFirst());
            assertThat(oldest.accountId()).isEqualTo(account.id());
            assertThat(oldest.amount()).isEqualTo(usd("10"));
            assertThat(oldest.balanceAfter()).isEqualTo(usd("10"));
            assertThat(oldest.transferId()).isNull();
            assertThat(oldest.createdAt()).isEqualTo(NOW);
        });
    }

    @ParameterizedTest
    @CsvSource({
        "EUR,  0.00, {},                 false",
        "PEN, -0.01, {},                 false",
        "PEN,  0.00, {OTHER},            false",
        "PEN,  0.01, {},                 true",
        "PEN,  0.00, {BANK_ORDER},       true"})
    void rejectsInvalidAccounts(String currency, String balance, String reasons, boolean closed) {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insertAccount(currency, balance, reasons, closed));
    }

    @ParameterizedTest
    @CsvSource({
        "OTHER,1.00,1.00,false",
        "DEPOSIT,0.00,1.00,false",
        "WITHDRAWAL,1.00,-0.01,false",
        "DEPOSIT,1.00,1.00,true",
        "WITHDRAWAL,1.00,1.00,true",
        "TRANSFER_IN,1.00,1.00,false",
        "TRANSFER_OUT,1.00,1.00,false"})
    void rejectsInvalidMovements(String type, String amount, String balanceAfter, boolean withTransfer) {
        UUID account = insertAccount("USD", "0.00", "{}", false);
        UUID transferId = withTransfer ? UUID.randomUUID() : null;

        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insertMovement(account, type, amount, balanceAfter, transferId));
    }

    @Test
    void acceptsValidMovementsOnlyOfExistingAccounts() {
        UUID account = insertAccount("PEN", "10.00", "{BANK_ORDER,HOLDER_SUSPENDED}", false);

        insertMovement(account, "DEPOSIT", "10.00", "10.00", null);
        insertMovement(account, "TRANSFER_OUT", "5.00", "5.00", UUID.randomUUID());

        assertThat(jdbc.queryForObject("select count(*) from accounts.movement where account_id = ?",
                Integer.class, account)).isEqualTo(2);
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insertMovement(UUID.randomUUID(), "DEPOSIT", "1.00", "1.00", null));
    }

    private Account account(UUID id, Money balance, DailyOutflow outflow, Set<FreezeReason> reasons,
            Instant closedAt) {
        return Account.restore(new AccountId(id), accounts.nextNumber(), ANA, balance, outflow, reasons, closedAt,
                NOW);
    }

    private static Money usd(String amount) {
        return new Money(new BigDecimal(amount), Currency.USD);
    }

    private void add(Account account) {
        transaction.executeWithoutResult(status -> accounts.add(account));
    }

    private void assertStored(Account expected) {
        assertThat(accounts.find(expected.id())).get().usingRecursiveComparison()
                .ignoringFields("events").isEqualTo(expected);
    }

    private UUID insertAccount(String currency, String balance, String reasons, boolean closed) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into accounts.account (id, account_number, holder_id, holder_name, currency, balance,
                                              freeze_reasons, outflow_day, outflow_amount, closed_at, created_at)
                values (?, lpad(nextval('accounts.account_number_seq')::text, 14, '0'), gen_random_uuid(), 'Ana', ?,
                        ?::numeric, ?::varchar[], current_date, 0, case when ? then now() end, now())
                """, id, currency, balance, reasons, closed);
        return id;
    }

    private void insertMovement(UUID account, String type, String amount, String balanceAfter, UUID transferId) {
        jdbc.update("""
                insert into accounts.movement (account_id, type, amount, balance_after, transfer_id, created_at)
                values (?, ?, ?::numeric, ?::numeric, ?, now())
                """, account, type, amount, balanceAfter, transferId);
    }
}
