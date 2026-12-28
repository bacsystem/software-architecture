package com.example.bankaccount.application;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.AccountRepository;
import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.Movement;
import com.example.bankaccount.domain.MovementRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Operaciones que mueven dinero. Todas bloquean las cuentas antes de leer su saldo. */
@Service
public class MoneyService {

    private final AccountRepository accounts;
    private final MovementRepository movements;

    public MoneyService(AccountRepository accounts, MovementRepository movements) {
        this.accounts = accounts;
        this.movements = movements;
    }

    @Transactional
    public Movement deposit(UUID accountId, BigDecimal amount) {
        return movements.save(lock(accountId).deposit(amount, now()));
    }

    @Transactional
    public Movement withdraw(UUID accountId, BigDecimal amount) {
        return movements.save(lock(accountId).withdraw(amount, now()));
    }

    @Transactional
    public Transfer transfer(UUID sourceId, UUID targetId, BigDecimal amount) {
        if (sourceId.equals(targetId)) {
            throw new BusinessRuleException(Rule.SAME_ACCOUNT_TRANSFER);
        }
        // Siempre en el mismo orden: dos transferencias cruzadas no pueden interbloquearse.
        boolean sourceFirst = sourceId.compareTo(targetId) < 0;
        Account first = lock(sourceFirst ? sourceId : targetId);
        Account second = lock(sourceFirst ? targetId : sourceId);
        Account source = sourceFirst ? first : second;
        Account target = sourceFirst ? second : first;
        if (source.getCurrency() != target.getCurrency()) {
            throw new BusinessRuleException(Rule.CURRENCY_MISMATCH);
        }

        UUID transferId = UUID.randomUUID();
        Instant now = now();
        Movement out = movements.save(source.transferOut(amount, transferId, now));
        movements.save(target.transferIn(amount, transferId, now));
        return new Transfer(transferId, sourceId, targetId, out.getAmount(), source.getCurrency(), now);
    }

    private Account lock(UUID accountId) {
        return accounts.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }

    private static Instant now() {
        // PostgreSQL guarda microsegundos: sin truncar, la respuesta no coincidiría con lo guardado.
        return Instant.now().truncatedTo(ChronoUnit.MICROS);
    }
}
