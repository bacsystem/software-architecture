package com.example.bank.accounts.domain;

import java.time.Instant;
import java.util.UUID;

/** Registro inmutable de un cambio de saldo. Solo lo crea {@link Account}. */
public final class Movement {

    private final Long id;
    private final AccountId accountId;
    private final MovementType type;
    private final Money amount;
    private final Money balanceAfter;
    private final UUID transferId;
    private final Instant createdAt;

    private Movement(Long id, AccountId accountId, MovementType type, Money amount, Money balanceAfter,
            UUID transferId, Instant createdAt) {
        this.id = id;
        this.accountId = accountId;
        this.type = type;
        this.amount = amount;
        this.balanceAfter = balanceAfter;
        this.transferId = transferId;
        this.createdAt = createdAt;
    }

    static Movement record(AccountId accountId, MovementType type, Money amount, Money balanceAfter,
            UUID transferId, Instant at) {
        return new Movement(null, accountId, type, amount, balanceAfter, transferId, at);
    }

    /** Reconstruye un movimiento guardado. */
    public static Movement restore(long id, AccountId accountId, MovementType type, Money amount, Money balanceAfter,
            UUID transferId, Instant createdAt) {
        return new Movement(id, accountId, type, amount, balanceAfter, transferId, createdAt);
    }

    /** Lo asigna el historial al guardarlo; antes es nulo. */
    public Long id() {
        return id;
    }

    public AccountId accountId() {
        return accountId;
    }

    public MovementType type() {
        return type;
    }

    public Money amount() {
        return amount;
    }

    public Money balanceAfter() {
        return balanceAfter;
    }

    /** Común a los dos movimientos de una transferencia; nulo en los demás. */
    public UUID transferId() {
        return transferId;
    }

    public Instant createdAt() {
        return createdAt;
    }
}
