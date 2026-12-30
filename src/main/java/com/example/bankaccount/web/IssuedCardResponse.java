package com.example.bankaccount.web;

import com.example.bankaccount.application.IssuedCard;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Única respuesta que incluye el número completo. */
record IssuedCardResponse(
        UUID id,
        UUID accountId,
        @Schema(example = "Ana Pérez") String holderName,
        @Schema(example = "9999991234567893") String cardNumber,
        @Schema(example = "**** **** **** 7893") String maskedNumber,
        LocalDate expiresOn,
        @Schema(example = "ACTIVE") String status,
        Instant createdAt) {

    static IssuedCardResponse from(IssuedCard issued) {
        CardResponse card = CardResponse.from(issued.card());
        return new IssuedCardResponse(card.id(), card.accountId(), card.holderName(), issued.number().value(),
                card.maskedNumber(), card.expiresOn(), card.status(), card.createdAt());
    }

    // Spring escribe las respuestas en el log en nivel DEBUG: el número completo no debe aparecer.
    @Override
    public String toString() {
        return "IssuedCardResponse[id=" + id + ", maskedNumber=" + maskedNumber + "]";
    }
}
