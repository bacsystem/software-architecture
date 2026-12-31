package com.example.bank.accounts.infrastructure;

import com.example.bank.accounts.domain.AccountId;
import com.example.bank.accounts.domain.Currency;
import com.example.bank.accounts.domain.Money;
import com.example.bank.accounts.domain.Movement;
import com.example.bank.accounts.domain.MovementType;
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
import java.util.UUID;
import org.hibernate.annotations.Immutable;

/** Fila de un movimiento. La moneda es la de su cuenta. */
@Entity
@Immutable
@Table(schema = "accounts", name = "movement")
class MovementEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false)
    private UUID accountId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MovementType type;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "balance_after", nullable = false, precision = 19, scale = 2)
    private BigDecimal balanceAfter;

    @Column(name = "transfer_id")
    private UUID transferId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected MovementEntity() {
    }

    static MovementEntity from(Movement movement) {
        MovementEntity entity = new MovementEntity();
        entity.accountId = movement.accountId().value();
        entity.type = movement.type();
        entity.amount = movement.amount().amount();
        entity.balanceAfter = movement.balanceAfter().amount();
        entity.transferId = movement.transferId();
        entity.createdAt = movement.createdAt();
        return entity;
    }

    Movement toDomain(Currency currency) {
        return Movement.restore(id, new AccountId(accountId), type, new Money(amount, currency),
                new Money(balanceAfter, currency), transferId, createdAt);
    }
}
