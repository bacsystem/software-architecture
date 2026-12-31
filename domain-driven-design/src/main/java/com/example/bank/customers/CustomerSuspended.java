package com.example.bank.customers;

import java.time.Instant;
import java.util.UUID;

/** El cliente ya no puede operar con el banco. */
public record CustomerSuspended(UUID customerId, Instant occurredAt) {
}
