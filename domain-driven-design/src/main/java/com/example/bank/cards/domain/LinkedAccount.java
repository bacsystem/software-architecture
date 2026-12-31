package com.example.bank.cards.domain;

import com.example.bank.shared.BusinessRuleException;
import java.util.Objects;
import java.util.UUID;

/** Cuenta vinculada: lo que este contexto necesita saber de una cuenta para emitirle una tarjeta. */
public record LinkedAccount(UUID id, CardholderName holderName, Status status) {

    public enum Status {
        ACTIVE,
        FROZEN,
        CLOSED
    }

    public LinkedAccount {
        Objects.requireNonNull(id);
        Objects.requireNonNull(holderName);
        Objects.requireNonNull(status);
    }

    public void requireActive() {
        switch (status) {
            case ACTIVE -> { }
            case FROZEN -> throw new BusinessRuleException(CardRule.ACCOUNT_FROZEN);
            case CLOSED -> throw new BusinessRuleException(CardRule.ACCOUNT_CLOSED);
        }
    }
}
