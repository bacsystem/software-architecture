package com.example.bankaccount.web;

import com.example.bankaccount.domain.Money;
import com.example.bankaccount.domain.Movement;
import java.time.Instant;
import java.util.UUID;

record MovementResponse(Long id, UUID accountId, String type, String amount, String balanceAfter,
        UUID transferId, Instant createdAt) {

    static MovementResponse from(Movement movement) {
        return new MovementResponse(movement.getId(), movement.getAccountId(), movement.getType().name(),
                Money.format(movement.getAmount()), Money.format(movement.getBalanceAfter()),
                movement.getTransferId(), movement.getCreatedAt());
    }
}
