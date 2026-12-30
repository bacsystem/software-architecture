package com.example.bankaccount.web;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

record AccountResponse(
        UUID id,
        @Schema(example = "00000000000001") String accountNumber,
        @Schema(example = "Ana Pérez") String holderName,
        @Schema(example = "PEN") String currency,
        @Schema(example = "150.00") String balance,
        Instant createdAt) {

    static AccountResponse from(Account account) {
        return new AccountResponse(account.getId(), account.getAccountNumber(), account.getHolderName(),
                account.getCurrency().name(), Money.format(account.getBalance()), account.getCreatedAt());
    }
}
