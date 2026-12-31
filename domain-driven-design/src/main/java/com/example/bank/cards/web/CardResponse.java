package com.example.bank.cards.web;

import com.example.bank.cards.domain.Card;
import com.example.bank.cards.domain.CardNumber;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

record CardResponse(
        UUID id,
        UUID accountId,
        @Schema(example = "Ana Pérez") String holderName,
        @Schema(example = "**** **** **** 7893") String maskedNumber,
        LocalDate expiresOn,
        @Schema(example = "ACTIVE") String status,
        List<String> blockReasons,
        Instant createdAt) {

    static CardResponse from(Card card) {
        return new CardResponse(card.id().value(), card.accountId(), card.holderName().value(),
                CardNumber.mask(card.lastFour()), card.expiresOn().value(), card.status().name(),
                card.blockReasons().stream().sorted().map(Enum::name).toList(), card.createdAt());
    }
}
