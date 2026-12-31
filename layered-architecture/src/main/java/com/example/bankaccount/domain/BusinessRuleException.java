package com.example.bankaccount.domain;

/** Operación bien formada que incumple una regla de negocio. */
public class BusinessRuleException extends RuntimeException {

    public enum Rule {
        INSUFFICIENT_FUNDS("El saldo no alcanza para la operación"),
        CURRENCY_MISMATCH("Las cuentas tienen monedas distintas"),
        SAME_ACCOUNT_TRANSFER("El origen y el destino son la misma cuenta"),
        ACTIVE_CARD_EXISTS("La cuenta ya tiene una tarjeta vigente"),
        CARD_CANCELLED("La tarjeta está cancelada"),
        CUSTOMER_ALREADY_EXISTS("Ya existe un cliente con ese documento");

        private final String message;

        Rule(String message) {
            this.message = message;
        }
    }

    private final Rule rule;

    public BusinessRuleException(Rule rule) {
        super(rule.message);
        this.rule = rule;
    }

    public Rule rule() {
        return rule;
    }
}
