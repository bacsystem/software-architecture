package com.example.bank.accounts.domain;

import com.example.bank.shared.BusinessRule;

public enum AccountRule implements BusinessRule {
    CUSTOMER_SUSPENDED("El cliente está suspendido"),
    ACCOUNT_FROZEN("La cuenta está congelada"),
    ACCOUNT_CLOSED("La cuenta está cerrada"),
    ACCOUNT_NOT_EMPTY("La cuenta todavía tiene saldo"),
    INSUFFICIENT_FUNDS("El saldo no alcanza para la operación"),
    DAILY_LIMIT_EXCEEDED("La operación supera el límite diario de la cuenta"),
    CURRENCY_MISMATCH("Las cuentas tienen monedas distintas"),
    SAME_ACCOUNT_TRANSFER("El origen y el destino son la misma cuenta");

    private final String message;

    AccountRule(String message) {
        this.message = message;
    }

    @Override
    public String message() {
        return message;
    }
}
