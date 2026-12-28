package com.example.bankaccount.web;

import com.example.bankaccount.domain.Card;
import com.example.bankaccount.domain.CardNumber;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

record CardResponse(UUID id, UUID accountId, String holderName, String maskedNumber, LocalDate expiresOn,
        String status, Instant createdAt) {

    static CardResponse from(Card card) {
        return new CardResponse(card.getId(), card.getAccountId(), card.getHolderName(),
                CardNumber.mask(card.getLastFour()), card.getExpiresOn(), card.getStatus().name(),
                card.getCreatedAt());
    }
}
