package com.example.bank.accounts.application;

import com.example.bank.accounts.domain.Account;
import com.example.bank.accounts.domain.AccountId;
import com.example.bank.accounts.domain.AccountRepository;
import com.example.bank.accounts.domain.DailyLimitPolicy;
import com.example.bank.accounts.domain.FundsTransfer;
import com.example.bank.accounts.domain.Money;
import com.example.bank.accounts.domain.Movement;
import com.example.bank.accounts.domain.MovementRepository;
import com.example.bank.shared.spring.SystemTime;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Operaciones que mueven dinero. Todas bloquean las cuentas antes de leer su saldo. */
@Service
public class MoneyService {

    private final AccountRepository accounts;
    private final MovementRepository movements;
    private final FundsTransfer transfers;
    private final DailyLimitPolicy limits;
    private final SystemTime time;

    MoneyService(AccountRepository accounts, MovementRepository movements, FundsTransfer transfers,
            DailyLimitPolicy limits, SystemTime time) {
        this.accounts = accounts;
        this.movements = movements;
        this.transfers = transfers;
        this.limits = limits;
        this.time = time;
    }

    @Transactional
    public Movement deposit(UUID accountId, BigDecimal amount) {
        Account account = lock(accountId);
        Movement movement = account.deposit(Money.forOperation(amount, account.currency()), time.now());
        accounts.save(account);
        return movements.add(movement);
    }

    @Transactional
    public Movement withdraw(UUID accountId, BigDecimal amount) {
        Account account = lock(accountId);
        Movement movement = account.withdraw(Money.forOperation(amount, account.currency()), limits, time.now());
        accounts.save(account);
        return movements.add(movement);
    }

    @Transactional
    public FundsTransfer.Result transfer(UUID sourceId, UUID targetId, BigDecimal amount) {
        AccountId sourceKey = new AccountId(sourceId);
        AccountId targetKey = new AccountId(targetId);
        FundsTransfer.requireDifferentAccounts(sourceKey, targetKey);

        List<Account> locked = accounts.lockAll(List.of(sourceKey, targetKey));
        Account source = pick(locked, sourceKey);
        Account target = pick(locked, targetKey);
        FundsTransfer.Result result = transfers.transfer(source, target, amount, limits, time.now());

        accounts.save(source);
        accounts.save(target);
        return new FundsTransfer.Result(result.transferId(), movements.add(result.out()), movements.add(result.in()));
    }

    private Account lock(UUID accountId) {
        return accounts.lock(new AccountId(accountId)).orElseThrow(() -> AccountService.notFound(accountId));
    }

    private static Account pick(List<Account> accounts, AccountId id) {
        return accounts.stream()
                .filter(account -> account.id().equals(id))
                .findFirst()
                .orElseThrow(() -> AccountService.notFound(id.value()));
    }
}
