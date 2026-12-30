package com.example.bankaccount.web;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;

record OpenAccountRequest(
        @NotNull(message = "Es obligatorio")
        UUID customerId,

        @NotNull(message = "Es obligatoria")
        @Pattern(regexp = "PEN|USD", message = "Debe ser PEN o USD")
        String currency) {
}
