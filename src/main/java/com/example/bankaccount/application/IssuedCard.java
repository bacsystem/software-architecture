package com.example.bankaccount.application;

import com.example.bankaccount.domain.Card;
import com.example.bankaccount.domain.CardNumber;

/** Tarjeta recién emitida. Es la única ocasión en que se conoce el número completo. */
public record IssuedCard(Card card, CardNumber number) {
}
