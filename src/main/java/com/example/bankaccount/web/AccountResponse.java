package com.example.bankaccount.web;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.Money;
import java.time.Instant;
import java.util.UUID;

record AccountResponse(UUID id, String accountNumber, String holderName, String currency,
        String balance, Instant createdAt) {

    static AccountResponse from(Account account) {
        return new AccountResponse(account.getId(), account.getAccountNumber(), account.getHolderName(),
                account.getCurrency().name(), Money.format(account.getBalance()), account.getCreatedAt());
    }
}
