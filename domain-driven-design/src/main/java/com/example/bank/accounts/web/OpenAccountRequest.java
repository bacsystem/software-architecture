package com.example.bank.accounts.web;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;

record OpenAccountRequest(
        @NotNull(message = "Es obligatorio")
        UUID customerId,

        @NotNull(message = "Es obligatoria")
        @Pattern(regexp = "PEN|USD", message = "Debe ser PEN o USD")
        @Schema(example = "PEN")
        String currency) {
}
