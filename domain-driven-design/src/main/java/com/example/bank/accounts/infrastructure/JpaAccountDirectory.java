package com.example.bank.accounts.infrastructure;

import com.example.bank.accounts.AccountDirectory;
import com.example.bank.accounts.AccountSummary;
import com.example.bank.accounts.AccountSummary.Standing;
import com.example.bank.accounts.domain.Account;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
class JpaAccountDirectory implements AccountDirectory {

    private final AccountJpa jpa;

    JpaAccountDirectory(AccountJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<AccountSummary> find(UUID accountId) {
        return jpa.findById(accountId).map(JpaAccountDirectory::summary);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<AccountSummary> findLocked(UUID accountId) {
        return jpa.findForUpdate(accountId).map(JpaAccountDirectory::summary);
    }

    private static AccountSummary summary(AccountEntity entity) {
        Account account = entity.toDomain();
        Standing standing = switch (account.status()) {
            case ACTIVE -> Standing.ACTIVE;
            case FROZEN -> Standing.FROZEN;
            case CLOSED -> Standing.CLOSED;
        };
        return new AccountSummary(account.id().value(), account.holder().name(), standing);
    }
}
