package com.example.bank.accounts.infrastructure;

import com.example.bank.accounts.domain.AccountId;
import com.example.bank.accounts.domain.Currency;
import com.example.bank.accounts.domain.Movement;
import com.example.bank.accounts.domain.MovementRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

@Repository
class JpaMovementRepository implements MovementRepository {

    private final MovementJpa jpa;
    private final AccountJpa accounts;

    JpaMovementRepository(MovementJpa jpa, AccountJpa accounts) {
        this.jpa = jpa;
        this.accounts = accounts;
    }

    @Override
    public Movement add(Movement movement) {
        return jpa.save(MovementEntity.from(movement)).toDomain(movement.amount().currency());
    }

    @Override
    public Page findByAccount(AccountId id, int page, int size) {
        Currency currency = accounts.findCurrency(id.value());
        var found = jpa.findByAccountIdOrderByIdDesc(id.value(), PageRequest.of(page, size));
        return new Page(found.map(movement -> movement.toDomain(currency)).getContent(), page, size,
                found.getTotalElements());
    }
}
