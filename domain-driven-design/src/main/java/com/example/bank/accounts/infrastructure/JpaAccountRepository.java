package com.example.bank.accounts.infrastructure;

import com.example.bank.accounts.domain.Account;
import com.example.bank.accounts.domain.AccountId;
import com.example.bank.accounts.domain.AccountNumber;
import com.example.bank.accounts.domain.AccountRepository;
import jakarta.persistence.EntityManager;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Repository;

@Repository
class JpaAccountRepository implements AccountRepository {

    private final AccountJpa jpa;
    private final EntityManager entities;

    JpaAccountRepository(AccountJpa jpa, EntityManager entities) {
        this.jpa = jpa;
        this.entities = entities;
    }

    @Override
    public AccountNumber nextNumber() {
        return AccountNumber.of(jpa.nextNumber());
    }

    /** Con persist: jpa.save consultaría antes si la cuenta existe, porque ya trae su id. */
    @Override
    public void add(Account account) {
        entities.persist(AccountEntity.from(account));
    }

    @Override
    public void save(Account account) {
        jpa.save(AccountEntity.from(account));
    }

    @Override
    public Optional<Account> find(AccountId id) {
        return jpa.findById(id.value()).map(AccountEntity::toDomain);
    }

    @Override
    public List<Account> findByHolder(UUID customerId) {
        return toDomain(jpa.findByHolderIdOrderByCreatedAtDescIdDesc(customerId));
    }

    @Override
    public Optional<Account> lock(AccountId id) {
        return jpa.findForUpdate(id.value()).map(AccountEntity::toDomain);
    }

    @Override
    public List<Account> lockAll(Collection<AccountId> ids) {
        return toDomain(jpa.findAllForUpdate(ids.stream().map(AccountId::value).toList()));
    }

    @Override
    public List<Account> lockOpenByHolder(UUID customerId) {
        return toDomain(jpa.findOpenForUpdate(customerId));
    }

    private static List<Account> toDomain(List<AccountEntity> entities) {
        return entities.stream().map(AccountEntity::toDomain).toList();
    }
}
