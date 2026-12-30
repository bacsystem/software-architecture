package com.example.bankaccount.web;

import com.example.bankaccount.domain.Money;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;
import tools.jackson.databind.annotation.JsonDeserialize;

record TransferRequest(
        @NotNull(message = "Es obligatoria")
        UUID sourceAccountId,

        @NotNull(message = "Es obligatoria")
        UUID targetAccountId,

        @NotNull(message = "Es obligatorio")
        @Pattern(regexp = Money.PATTERN,
                message = "Debe ser mayor que 0, con 12 enteros y 2 decimales como máximo")
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        @Schema(example = "50.00")
        String amount) {
}
