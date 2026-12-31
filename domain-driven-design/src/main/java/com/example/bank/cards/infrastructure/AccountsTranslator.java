package com.example.bank.cards.infrastructure;

import com.example.bank.accounts.AccountDirectory;
import com.example.bank.accounts.AccountSummary;
import com.example.bank.cards.application.CardAccounts;
import com.example.bank.cards.domain.CardholderName;
import com.example.bank.cards.domain.LinkedAccount;
import com.example.bank.shared.NotFoundException;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Capa anticorrupción frente a Cuentas: traduce una cuenta a lo que importa de ella para una tarjeta, sin decidir
 * si puede tenerla. Si Cuentas cambia su lenguaje publicado, solo cambian esta clase y {@link AccountEventsListener}.
 */
@Component
class AccountsTranslator implements CardAccounts {

    private final AccountDirectory accounts;

    AccountsTranslator(AccountDirectory accounts) {
        this.accounts = accounts;
    }

    @Override
    public LinkedAccount lock(UUID accountId) {
        AccountSummary account = accounts.findLocked(accountId).orElseThrow(() -> notFound(accountId));
        LinkedAccount.Status status = switch (account.standing()) {
            case ACTIVE -> LinkedAccount.Status.ACTIVE;
            case FROZEN -> LinkedAccount.Status.FROZEN;
            case CLOSED -> LinkedAccount.Status.CLOSED;
        };
        return new LinkedAccount(account.id(), new CardholderName(account.holderName()), status);
    }

    @Override
    public void requireExisting(UUID accountId) {
        if (accounts.find(accountId).isEmpty()) {
            throw notFound(accountId);
        }
    }

    private static NotFoundException notFound(UUID accountId) {
        return new NotFoundException(ACCOUNT_NOT_FOUND, "No existe la cuenta " + accountId);
    }
}
