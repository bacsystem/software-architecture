package com.example.bankaccount.domain;

import com.example.bankaccount.domain.BusinessRuleException.Rule;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

/** Cuenta bancaria. Todo cambio de saldo devuelve el movimiento que hay que guardar. */
@Entity
@Table(name = "account")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "account_number", nullable = false, updatable = false, length = 14)
    private String accountNumber;

    /** Nulo solo en las cuentas anteriores al registro de clientes. */
    @Column(name = "customer_id", updatable = false)
    private UUID customerId;

    @Column(name = "holder_name", nullable = false, length = 120)
    private String holderName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 3)
    private Currency currency;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Account() {
    }

    public Account(long number, Customer customer, Currency currency, Instant createdAt) {
        this.accountNumber = String.format(Locale.ROOT, "%014d", number);
        this.customerId = customer.getId();
        this.holderName = customer.holderName();
        this.currency = currency;
        this.balance = Money.ZERO;
        this.createdAt = createdAt;
    }

    public Movement deposit(BigDecimal amount, Instant at) {
        return credit(MovementType.DEPOSIT, amount, null, at);
    }

    public Movement withdraw(BigDecimal amount, Instant at) {
        return debit(MovementType.WITHDRAWAL, amount, null, at);
    }

    public Movement transferOut(BigDecimal amount, UUID transferId, Instant at) {
        return debit(MovementType.TRANSFER_OUT, amount, transferId, at);
    }

    public Movement transferIn(BigDecimal amount, UUID transferId, Instant at) {
        return credit(MovementType.TRANSFER_IN, amount, transferId, at);
    }

    private Movement credit(MovementType type, BigDecimal amount, UUID transferId, Instant at) {
        BigDecimal valid = Money.requireValid(amount);
        balance = balance.add(valid);
        return new Movement(id, type, valid, balance, transferId, at);
    }

    private Movement debit(MovementType type, BigDecimal amount, UUID transferId, Instant at) {
        BigDecimal valid = Money.requireValid(amount);
        if (balance.compareTo(valid) < 0) {
            throw new BusinessRuleException(Rule.INSUFFICIENT_FUNDS);
        }
        balance = balance.subtract(valid);
        return new Movement(id, type, valid, balance, transferId, at);
    }

    public UUID getId() {
        return id;
    }

    public String getAccountNumber() {
        return accountNumber;
    }

    public UUID getCustomerId() {
        return customerId;
    }

    public String getHolderName() {
        return holderName;
    }

    public Currency getCurrency() {
        return currency;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
