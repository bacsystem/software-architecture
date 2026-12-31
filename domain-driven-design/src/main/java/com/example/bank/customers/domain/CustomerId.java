package com.example.bank.customers.domain;

import java.util.Objects;
import java.util.UUID;

public record CustomerId(UUID value) {

    public CustomerId {
        Objects.requireNonNull(value);
    }

    public static CustomerId random() {
        return new CustomerId(UUID.randomUUID());
    }
}
