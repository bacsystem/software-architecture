package com.example.bankaccount.web;

import com.example.bankaccount.domain.PersonalData;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

record ContactRequest(
        @NotNull(message = "Es obligatorio")
        @ValidPhone
        @Schema(pattern = ValidPhone.INPUT_PATTERN, example = "987654321")
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        String phone,

        @NotNull(message = "Es obligatorio")
        @Email(message = EMAIL_MESSAGE)
        @Pattern(regexp = EMAIL_TEXT, message = EMAIL_MESSAGE)
        @Size(max = 254, message = "Admite 254 caracteres como máximo")
        @Schema(example = "ana.nueva@example.com")
        String email) {

    static final String EMAIL_MESSAGE = "Debe ser un correo válido";

    // @Email acepta la cadena vacía y los sustitutos Unicode sueltos, que PostgreSQL no puede guardar.
    static final String EMAIL_TEXT = "[^\\p{Cc}\\p{Cs}]+";

    ContactRequest {
        phone = PersonalData.normalizePhone(phone);
        email = PersonalData.stripSpaces(email);
    }

    /** Sin datos personales: Spring registra las peticiones en DEBUG. */
    @Override
    public String toString() {
        return "ContactRequest[]";
    }
}
