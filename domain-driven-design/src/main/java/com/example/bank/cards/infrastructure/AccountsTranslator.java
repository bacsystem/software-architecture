package com.example.bank.cards.infrastructure;

import com.example.bank.accounts.AccountDirectory;
import com.example.bank.accounts.AccountSummary;
import com.example.bank.cards.application.CardAccounts;
import com.example.bank.cards.domain.CardRule;
import com.example.bank.cards.domain.CardholderName;
import com.example.bank.shared.BusinessRuleException;
import com.example.bank.shared.NotFoundException;
import java.util.UUID;
import org.springframework.stereotype.Component;

/**
 * Capa anticorrupción frente a Cuentas: traduce una cuenta a lo que importa de ella para una tarjeta. Si Cuentas
 * cambia su lenguaje publicado, solo cambian esta clase y {@link AccountEventsListener}.
 */
@Component
class AccountsTranslator implements CardAccounts {

    private final AccountDirectory accounts;

    AccountsTranslator(AccountDirectory accounts) {
        this.accounts = accounts;
    }

    @Override
    public CardholderName requireAbleToHaveCards(UUID accountId) {
        AccountSummary account = accounts.findLocked(accountId).orElseThrow(() -> notFound(accountId));
        return switch (account.standing()) {
            case ACTIVE -> new CardholderName(account.holderName());
            case FROZEN -> throw new BusinessRuleException(CardRule.ACCOUNT_FROZEN);
            case CLOSED -> throw new BusinessRuleException(CardRule.ACCOUNT_CLOSED);
        };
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
