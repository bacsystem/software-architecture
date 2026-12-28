package com.example.bankaccount.web;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

record OpenAccountRequest(
        @NotBlank(message = "Es obligatorio")
        @Size(max = 120, message = "Admite 120 caracteres como máximo")
        String holderName,

        @NotNull(message = "Es obligatoria")
        @Pattern(regexp = "PEN|USD", message = "Debe ser PEN o USD")
        String currency) {

    OpenAccountRequest {
        holderName = holderName == null ? null : holderName.strip();
    }
}
