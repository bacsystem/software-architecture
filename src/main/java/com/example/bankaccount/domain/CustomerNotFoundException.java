package com.example.bankaccount.domain;

import java.util.UUID;

public class CustomerNotFoundException extends RuntimeException {

    public CustomerNotFoundException(UUID customerId) {
        super("No existe el cliente " + customerId);
    }
}
