package com.example.bankaccount.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import tools.jackson.databind.annotation.JsonDeserialize;

record TransferRequest(
        @NotNull(message = "Es obligatoria")
        UUID sourceAccountId,

        @NotNull(message = "Es obligatoria")
        UUID targetAccountId,

        @NotNull(message = "Es obligatorio")
        @ValidAmount
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        @Schema(example = "50.00")
        String amount) {
}
