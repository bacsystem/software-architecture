package com.example.bank.cards.domain;

import com.example.bank.shared.BusinessRule;

public enum CardRule implements BusinessRule {
    ACCOUNT_FROZEN("La cuenta está congelada"),
    ACCOUNT_CLOSED("La cuenta está cerrada"),
    ACTIVE_CARD_EXISTS("La cuenta ya tiene una tarjeta vigente"),
    CARD_CANCELLED("La tarjeta está cancelada");

    private final String message;

    CardRule(String message) {
        this.message = message;
    }

    @Override
    public String message() {
        return message;
    }
}
