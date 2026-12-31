package com.example.bankaccount.web;

import com.example.bankaccount.domain.PersonalData;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.annotation.JsonDeserialize;

record ContactRequest(
        @NotNull(message = "Es obligatorio")
        @ValidPhone
        @Schema(pattern = ValidPhone.INPUT_PATTERN, example = "987654321")
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        String phone,

        @NotNull(message = "Es obligatorio")
        @ValidEmail
        @Schema(example = "ana.nueva@example.com")
        String email) {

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
