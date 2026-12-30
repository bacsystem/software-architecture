package com.example.bankaccount.application;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.AccountRepository;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.domain.Movement;
import com.example.bankaccount.domain.MovementRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accounts;
    private final MovementRepository movements;

    public AccountService(AccountRepository accounts, MovementRepository movements) {
        this.accounts = accounts;
        this.movements = movements;
    }

    @Transactional
    public Account open(String holderName, Currency currency) {
        // PostgreSQL guarda microsegundos: sin truncar, la respuesta no coincidiría con lo guardado.
        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        return accounts.save(new Account(accounts.nextAccountNumber(), holderName, currency, now));
    }

    @Transactional(readOnly = true)
    public Account get(UUID accountId) {
        return accounts.findById(accountId).orElseThrow(() -> new AccountNotFoundException(accountId));
    }

    @Transactional(readOnly = true)
    public Page<Movement> movements(UUID accountId, int page, int size) {
        if (!accounts.existsById(accountId)) {
            throw new AccountNotFoundException(accountId);
        }
        return movements.findByAccountIdOrderByIdDesc(accountId, PageRequest.of(page, size));
    }
}
