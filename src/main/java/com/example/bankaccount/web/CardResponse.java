package com.example.bankaccount.web;

import com.example.bankaccount.domain.Card;
import com.example.bankaccount.domain.CardNumber;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

record CardResponse(
        UUID id,
        UUID accountId,
        @Schema(example = "Ana Pérez") String holderName,
        @Schema(example = "**** **** **** 7893") String maskedNumber,
        LocalDate expiresOn,
        @Schema(example = "ACTIVE") String status,
        Instant createdAt) {

    static CardResponse from(Card card) {
        return new CardResponse(card.getId(), card.getAccountId(), card.getHolderName(),
                CardNumber.mask(card.getLastFour()), card.getExpiresOn(), card.getStatus().name(),
                card.getCreatedAt());
    }
}
