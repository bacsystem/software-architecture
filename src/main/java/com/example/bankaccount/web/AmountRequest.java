package com.example.bankaccount.web;

import com.example.bankaccount.domain.Money;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import tools.jackson.databind.annotation.JsonDeserialize;

record AmountRequest(
        @NotNull(message = "Es obligatorio")
        @Pattern(regexp = Money.PATTERN,
                message = "Debe ser mayor que 0, con 12 enteros y 2 decimales como máximo")
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        String amount) {
}
