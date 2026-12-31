package com.example.bank.cards.domain;

import java.util.Objects;
import java.util.UUID;

public record CardId(UUID value) {

    public CardId {
        Objects.requireNonNull(value);
    }

    public static CardId random() {
        return new CardId(UUID.randomUUID());
    }
}
