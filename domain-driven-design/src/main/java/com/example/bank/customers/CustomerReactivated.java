package com.example.bank.customers;

import java.time.Instant;
import java.util.UUID;

/** Un cliente suspendido vuelve a poder operar con el banco. */
public record CustomerReactivated(UUID customerId, Instant occurredAt) {
}
