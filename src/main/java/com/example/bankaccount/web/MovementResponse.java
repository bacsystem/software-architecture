package com.example.bankaccount.web;

import com.example.bankaccount.domain.Money;
import com.example.bankaccount.domain.Movement;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

record MovementResponse(
        @Schema(example = "1") Long id,
        UUID accountId,
        @Schema(example = "DEPOSIT") String type,
        @Schema(example = "150.00") String amount,
        @Schema(example = "150.00") String balanceAfter,
        UUID transferId,
        Instant createdAt) {

    static MovementResponse from(Movement movement) {
        return new MovementResponse(movement.getId(), movement.getAccountId(), movement.getType().name(),
                Money.format(movement.getAmount()), Money.format(movement.getBalanceAfter()),
                movement.getTransferId(), movement.getCreatedAt());
    }
}
