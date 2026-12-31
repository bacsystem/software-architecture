package com.example.bank.accounts.domain;

import com.example.bank.accounts.AccountClosed;
import com.example.bank.accounts.AccountFrozen;
import com.example.bank.accounts.AccountUnfrozen;
import com.example.bank.shared.AggregateRoot;
import com.example.bank.shared.BusinessRuleException;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Cuenta bancaria. Protege su saldo, su estado y su límite diario; comprueba todas las reglas antes de
 * cambiar nada. Todo cambio de saldo devuelve el movimiento que hay que guardar.
 */
public final class Account extends AggregateRoot {

    private final AccountId id;
    private final AccountNumber number;
    private final AccountHolder holder;
    private final Instant createdAt;
    private final Set<FreezeReason> freezeReasons = EnumSet.noneOf(FreezeReason.class);
    private Money balance;
    private DailyOutflow outflow;
    private Instant closedAt;

    private Account(AccountId id, AccountNumber number, AccountHolder holder, Money balance, DailyOutflow outflow,
            Set<FreezeReason> freezeReasons, Instant closedAt, Instant createdAt) {
        this.id = id;
        this.number = number;
        this.holder = holder;
        this.balance = balance;
        this.outflow = outflow;
        this.freezeReasons.addAll(freezeReasons);
        this.closedAt = closedAt;
        this.createdAt = createdAt;
    }

    public static Account open(AccountNumber number, Applicant applicant, Currency currency, Instant at) {
        if (applicant.suspended()) {
            throw new BusinessRuleException(AccountRule.CUSTOMER_SUSPENDED);
        }
        return new Account(AccountId.random(), number, applicant.holder(), Money.zero(currency),
                DailyOutflow.none(currency), Set.of(), null, at);
    }

    /** Reconstruye una cuenta guardada. */
    public static Account restore(AccountId id, AccountNumber number, AccountHolder holder, Money balance,
            DailyOutflow outflow, Set<FreezeReason> freezeReasons, Instant closedAt, Instant createdAt) {
        return new Account(id, number, holder, balance, outflow, freezeReasons, closedAt, createdAt);
    }

    public Movement deposit(Money amount, Instant at) {
        return credit(MovementType.DEPOSIT, amount, null, at);
    }

    public Movement withdraw(Money amount, DailyLimitPolicy limits, Instant at) {
        return debit(MovementType.WITHDRAWAL, amount, null, limits, at);
    }

    Movement transferOut(Money amount, UUID transferId, DailyLimitPolicy limits, Instant at) {
        return debit(MovementType.TRANSFER_OUT, amount, transferId, limits, at);
    }

    Movement transferIn(Money amount, UUID transferId, Instant at) {
        return credit(MovementType.TRANSFER_IN, amount, transferId, at);
    }

    private Movement credit(MovementType type, Money amount, UUID transferId, Instant at) {
        requireSomeMoney(amount);
        requireOpen();
        balance = balance.plus(amount);
        return Movement.record(id, type, amount, balance, transferId, at);
    }

    private Movement debit(MovementType type, Money amount, UUID transferId, DailyLimitPolicy limits, Instant at) {
        requireSomeMoney(amount);
        requireActive();
        if (amount.isGreaterThan(balance)) {
            throw new BusinessRuleException(AccountRule.INSUFFICIENT_FUNDS);
        }
        DailyOutflow updated = outflow.plus(limits.dayOf(at), amount);
        if (updated.amount().isGreaterThan(limits.limitFor(currency()))) {
            throw new BusinessRuleException(AccountRule.DAILY_LIMIT_EXCEEDED);
        }
        outflow = updated;
        balance = balance.minus(amount);
        return Movement.record(id, type, amount, balance, transferId, at);
    }

    private static void requireSomeMoney(Money amount) {
        if (amount.isZero()) {
            throw new IllegalArgumentException("Importe no válido");
        }
    }

    public void freeze(FreezeReason reason, Instant at) {
        requireOpen();
        boolean wasActive = freezeReasons.isEmpty();
        freezeReasons.add(reason);
        if (wasActive) {
            register(new AccountFrozen(id.value(), at));
        }
    }

    public void unfreeze(FreezeReason reason, Instant at) {
        requireOpen();
        if (freezeReasons.remove(reason) && freezeReasons.isEmpty()) {
            register(new AccountUnfrozen(id.value(), at));
        }
    }

    public void close(Instant at) {
        if (status() == AccountStatus.CLOSED) {
            return;
        }
        requireActive();
        if (!balance.isZero()) {
            throw new BusinessRuleException(AccountRule.ACCOUNT_NOT_EMPTY);
        }
        closedAt = at;
        register(new AccountClosed(id.value(), at));
    }

    void requireOpen() {
        if (status() == AccountStatus.CLOSED) {
            throw new BusinessRuleException(AccountRule.ACCOUNT_CLOSED);
        }
    }

    void requireActive() {
        requireOpen();
        if (status() == AccountStatus.FROZEN) {
            throw new BusinessRuleException(AccountRule.ACCOUNT_FROZEN);
        }
    }

    /** Se deduce de los datos: no puede haber una cuenta activa con motivos de congelamiento. */
    public AccountStatus status() {
        if (closedAt != null) {
            return AccountStatus.CLOSED;
        }
        return freezeReasons.isEmpty() ? AccountStatus.ACTIVE : AccountStatus.FROZEN;
    }

    public AccountId id() {
        return id;
    }

    public AccountNumber number() {
        return number;
    }

    public AccountHolder holder() {
        return holder;
    }

    public Currency currency() {
        return balance.currency();
    }

    public Money balance() {
        return balance;
    }

    public DailyOutflow outflow() {
        return outflow;
    }

    public Set<FreezeReason> freezeReasons() {
        return Set.copyOf(freezeReasons);
    }

    /** Nulo mientras la cuenta no esté cerrada. */
    public Instant closedAt() {
        return closedAt;
    }

    public Instant createdAt() {
        return createdAt;
    }

    /** Sin el titular ni el saldo, para que no lleguen al log. */
    @Override
    public String toString() {
        return "Account[id=" + id.value() + ", status=" + status() + "]";
    }
}
