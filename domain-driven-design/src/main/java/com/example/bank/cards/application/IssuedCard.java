package com.example.bank.cards.application;

import com.example.bank.cards.domain.Card;
import com.example.bank.cards.domain.CardNumber;

/** Tarjeta recién emitida. Es la única ocasión en que se conoce el número completo. */
public record IssuedCard(Card card, CardNumber number) {
}
