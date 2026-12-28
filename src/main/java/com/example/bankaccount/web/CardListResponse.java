package com.example.bankaccount.web;

import com.example.bankaccount.domain.Card;
import java.util.List;

record CardListResponse(List<CardResponse> items) {

    static CardListResponse from(List<Card> cards) {
        return new CardListResponse(cards.stream().map(CardResponse::from).toList());
    }
}
