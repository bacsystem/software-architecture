package com.example.bankaccount.web;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record OpenAccountRequest(
        @NotNull(message = "Es obligatorio")
        @Pattern(regexp = VALID_NAME,
                message = "Debe tener alguna letra o número y no admite caracteres de control")
        @Size(max = 120, message = "Admite 120 caracteres como máximo")
        String holderName,

        @NotNull(message = "Es obligatoria")
        @Pattern(regexp = "PEN|USD", message = "Debe ser PEN o USD")
        String currency) {

    // PostgreSQL no puede guardar el carácter nulo ni los sustitutos Unicode sueltos.
    private static final String VALID_NAME = "(?=.*[\\p{L}\\p{N}])[^\\p{Cc}\\p{Cs}]*";

    OpenAccountRequest {
        holderName = holderName == null ? null : holderName.strip();
    }
}
