package com.example.bank.customers.domain;

import com.example.bank.shared.BusinessRule;

public enum CustomerRule implements BusinessRule {
    CUSTOMER_ALREADY_EXISTS("Ya existe un cliente con ese documento");

    private final String message;

    CustomerRule(String message) {
        this.message = message;
    }

    @Override
    public String message() {
        return message;
    }
}
