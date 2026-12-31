package com.example.bank.accounts;

import java.time.Instant;
import java.util.UUID;

/** La cuenta ya no permite sacar dinero. Se publica con el primer motivo, no con los siguientes. */
public record AccountFrozen(UUID accountId, Instant occurredAt) {
}
