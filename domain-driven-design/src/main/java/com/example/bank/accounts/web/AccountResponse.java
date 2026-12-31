package com.example.bank.accounts.web;

import com.example.bank.accounts.domain.Account;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

record AccountResponse(
        UUID id,
        @Schema(example = "00000000000001") String accountNumber,
        @Schema(example = "Ana Pérez") String holderName,
        @Schema(example = "PEN") String currency,
        @Schema(example = "150.00") String balance,
        @Schema(example = "ACTIVE") String status,
        List<String> freezeReasons,
        Instant createdAt) {

    static AccountResponse from(Account account) {
        return new AccountResponse(account.id().value(), account.number().value(), account.holder().name(),
                account.currency().name(), account.balance().format(), account.status().name(),
                account.freezeReasons().stream().sorted().map(Enum::name).toList(), account.createdAt());
    }
}
