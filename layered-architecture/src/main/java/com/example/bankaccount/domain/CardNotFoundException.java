package com.example.bankaccount.domain;

import java.util.UUID;

public class CardNotFoundException extends RuntimeException {

    public CardNotFoundException(UUID cardId) {
        super("No existe la tarjeta " + cardId);
    }
}
