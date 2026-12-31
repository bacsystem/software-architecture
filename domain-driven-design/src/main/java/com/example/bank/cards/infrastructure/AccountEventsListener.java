package com.example.bank.cards.infrastructure;

import com.example.bank.accounts.AccountClosed;
import com.example.bank.accounts.AccountFrozen;
import com.example.bank.accounts.AccountUnfrozen;
import com.example.bank.cards.application.CardService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Reacciona a Cuentas en su misma transacción: si la tarjeta no se puede cambiar, la cuenta tampoco cambia. */
@Component
class AccountEventsListener {

    private final CardService cards;

    AccountEventsListener(CardService cards) {
        this.cards = cards;
    }

    @EventListener
    void on(AccountFrozen event) {
        cards.accountFrozen(event.accountId());
    }

    @EventListener
    void on(AccountUnfrozen event) {
        cards.accountUnfrozen(event.accountId());
    }

    @EventListener
    void on(AccountClosed event) {
        cards.accountClosed(event.accountId());
    }
}
