package com.example.bank.accounts;

import java.time.Instant;
import java.util.UUID;

/** La cuenta vuelve a estar activa: no le queda ningún motivo de congelamiento. */
public record AccountUnfrozen(UUID accountId, Instant occurredAt) {
}
