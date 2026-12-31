package com.example.bank.accounts.infrastructure;

import com.example.bank.accounts.domain.Account;
import com.example.bank.accounts.domain.AccountHolder;
import com.example.bank.accounts.domain.AccountId;
import com.example.bank.accounts.domain.AccountNumber;
import com.example.bank.accounts.domain.Currency;
import com.example.bank.accounts.domain.DailyOutflow;
import com.example.bank.accounts.domain.FreezeReason;
import com.example.bank.accounts.domain.Money;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

/** Fila de una cuenta. Las reglas están en {@link Account}; esta clase solo traduce a columnas. */
@Entity
@Table(schema = "accounts", name = "account")
class AccountEntity {

    @Id
    private UUID id;

    @Column(name = "account_number", nullable = false, updatable = false, length = 14)
    private String accountNumber;

    @Column(name = "holder_id", nullable = false, updatable = false)
    private UUID holderId;

    @Column(name = "holder_name", nullable = false, updatable = false, length = 120)
    private String holderName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false, length = 3)
    private Currency currency;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @Enumerated(EnumType.STRING)
    @Column(name = "freeze_reasons", nullable = false, length = 20)
    private Set<FreezeReason> freezeReasons;

    @Column(name = "outflow_day", nullable = false)
    private LocalDate outflowDay;

    @Column(name = "outflow_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal outflowAmount;

    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AccountEntity() {
    }

    static AccountEntity from(Account account) {
        AccountEntity entity = new AccountEntity();
        entity.id = account.id().value();
        entity.accountNumber = account.number().value();
        entity.holderId = account.holder().customerId();
        entity.holderName = account.holder().name();
        entity.currency = account.currency();
        entity.balance = account.balance().amount();
        entity.freezeReasons = account.freezeReasons();
        entity.outflowDay = account.outflow().day();
        entity.outflowAmount = account.outflow().amount().amount();
        entity.closedAt = account.closedAt();
        entity.createdAt = account.createdAt();
        return entity;
    }

    Account toDomain() {
        return Account.restore(new AccountId(id), new AccountNumber(accountNumber),
                new AccountHolder(holderId, holderName), new Money(balance, currency),
                new DailyOutflow(outflowDay, new Money(outflowAmount, currency)), freezeReasons, closedAt, createdAt);
    }
}
