package com.example.bank.shared;

/** Operación bien formada que incumple una regla de negocio. */
public class BusinessRuleException extends RuntimeException {

    private final transient BusinessRule rule;

    public BusinessRuleException(BusinessRule rule) {
        super(rule.message());
        this.rule = rule;
    }

    public BusinessRule rule() {
        return rule;
    }
}
