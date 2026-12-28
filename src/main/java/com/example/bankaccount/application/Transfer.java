package com.example.bankaccount.application;

import com.example.bankaccount.domain.Currency;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Resultado de una transferencia completada. */
public record Transfer(UUID transferId, UUID sourceAccountId, UUID targetAccountId,
        BigDecimal amount, Currency currency, Instant createdAt) {
}
