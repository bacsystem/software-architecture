package com.example.bank.cards.web;

import com.example.bank.cards.domain.Card;
import java.util.List;

record CardListResponse(List<CardResponse> items) {

    static CardListResponse from(List<Card> cards) {
        return new CardListResponse(cards.stream().map(CardResponse::from).toList());
    }
}
