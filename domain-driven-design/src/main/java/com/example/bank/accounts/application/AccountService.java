package com.example.bank.accounts.application;

import com.example.bank.accounts.domain.Account;
import com.example.bank.accounts.domain.AccountHolder;
import com.example.bank.accounts.domain.AccountId;
import com.example.bank.accounts.domain.AccountRepository;
import com.example.bank.accounts.domain.Currency;
import com.example.bank.accounts.domain.FreezeReason;
import com.example.bank.accounts.domain.MovementRepository;
import com.example.bank.shared.NotFoundException;
import com.example.bank.shared.spring.DomainEvents;
import com.example.bank.shared.spring.SystemTime;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.function.BiConsumer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Casos de uso del ciclo de vida de las cuentas y sus consultas. */
@Service
public class AccountService {

    public static final String ACCOUNT_NOT_FOUND = "ACCOUNT_NOT_FOUND";

    private final AccountRepository accounts;
    private final MovementRepository movements;
    private final AccountHolders holders;
    private final DomainEvents events;
    private final SystemTime time;

    AccountService(AccountRepository accounts, MovementRepository movements, AccountHolders holders,
            DomainEvents events, SystemTime time) {
        this.accounts = accounts;
        this.movements = movements;
        this.holders = holders;
        this.events = events;
        this.time = time;
    }

    @Transactional
    public Account open(UUID customerId, Currency currency) {
        AccountHolder holder = holders.requireAbleToOpen(customerId);
        Account account = Account.open(accounts.nextNumber(), holder, currency, time.now());
        accounts.add(account);
        return account;
    }

    @Transactional(readOnly = true)
    public Account get(UUID accountId) {
        return accounts.find(new AccountId(accountId)).orElseThrow(() -> notFound(accountId));
    }

    @Transactional(readOnly = true)
    public List<Account> listByHolder(UUID customerId) {
        holders.requireExisting(customerId);
        return accounts.findByHolder(customerId);
    }

    @Transactional(readOnly = true)
    public MovementRepository.Page movements(UUID accountId, int page, int size) {
        return movements.findByAccount(get(accountId).id(), page, size);
    }

    /** Congela por decisión del banco. */
    @Transactional
    public Account freeze(UUID accountId) {
        return change(accountId, (account, now) -> account.freeze(FreezeReason.BANK_ORDER, now));
    }

    /** Retira la decisión del banco. La cuenta sigue congelada si le queda otro motivo. */
    @Transactional
    public Account unfreeze(UUID accountId) {
        return change(accountId, (account, now) -> account.unfreeze(FreezeReason.BANK_ORDER, now));
    }

    @Transactional
    public Account close(UUID accountId) {
        return change(accountId, Account::close);
    }

    @Transactional
    public void freezeAllOf(UUID customerId) {
        changeAllOf(customerId, (account, now) -> account.freeze(FreezeReason.HOLDER_SUSPENDED, now));
    }

    @Transactional
    public void unfreezeAllOf(UUID customerId) {
        changeAllOf(customerId, (account, now) -> account.unfreeze(FreezeReason.HOLDER_SUSPENDED, now));
    }

    private Account change(UUID accountId, BiConsumer<Account, Instant> action) {
        Account account = accounts.lock(new AccountId(accountId)).orElseThrow(() -> notFound(accountId));
        action.accept(account, time.now());
        accounts.save(account);
        events.publish(account);
        return account;
    }

    /** Publica cuando ya tiene todas las cuentas: así se bloquean siempre antes que las tarjetas. */
    private void changeAllOf(UUID customerId, BiConsumer<Account, Instant> action) {
        List<Account> open = accounts.lockOpenByHolder(customerId);
        Instant now = time.now();
        open.forEach(account -> {
            action.accept(account, now);
            accounts.save(account);
        });
        open.forEach(events::publish);
    }

    static NotFoundException notFound(UUID accountId) {
        return new NotFoundException(ACCOUNT_NOT_FOUND, "No existe la cuenta " + accountId);
    }
}
