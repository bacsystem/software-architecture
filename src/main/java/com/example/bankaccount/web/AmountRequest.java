package com.example.bankaccount.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.annotation.JsonDeserialize;

record AmountRequest(
        @NotNull(message = "Es obligatorio")
        @ValidAmount
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        @Schema(example = "150.00")
        String amount) {
}
