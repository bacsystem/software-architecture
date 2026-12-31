package com.example.bank.accounts;

import java.time.Instant;
import java.util.UUID;

/** La cuenta se cerró para siempre. */
public record AccountClosed(UUID accountId, Instant occurredAt) {
}
