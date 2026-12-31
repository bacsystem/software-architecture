package com.example.bank.accounts.domain;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Colección de cuentas. Los métodos lock reservan lo que leen hasta que termine la transacción, siempre en el
 * mismo orden: dos operaciones con las mismas cuentas no pueden interbloquearse.
 */
public interface AccountRepository {

    AccountNumber nextNumber();

    void add(Account account);

    void save(Account account);

    Optional<Account> find(AccountId id);

    /** Las más recientes primero. */
    List<Account> findByHolder(UUID customerId);

    Optional<Account> lock(AccountId id);

    /** Las que existan, en el orden en que se bloquean. */
    List<Account> lockAll(Collection<AccountId> ids);

    /** Las cuentas no cerradas del titular. */
    List<Account> lockOpenByHolder(UUID customerId);
}
