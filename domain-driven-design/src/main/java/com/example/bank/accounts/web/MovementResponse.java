package com.example.bank.accounts.web;

import com.example.bank.accounts.domain.Movement;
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
        return new MovementResponse(movement.id(), movement.accountId().value(), movement.type().name(),
                movement.amount().format(), movement.balanceAfter().format(), movement.transferId(),
                movement.createdAt());
    }
}
