package com.example.bankaccount.domain;

import java.util.UUID;

public class AccountNotFoundException extends RuntimeException {

    public AccountNotFoundException(UUID accountId) {
        super("No existe la cuenta " + accountId);
    }
}
