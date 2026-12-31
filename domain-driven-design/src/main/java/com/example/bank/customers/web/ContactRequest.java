package com.example.bank.customers.web;

import com.example.bank.customers.domain.ContactDetails;
import com.example.bank.customers.domain.EmailAddress;
import com.example.bank.customers.domain.PhoneNumber;
import com.example.bank.shared.web.TextOnlyDeserializer;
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
        phone = PhoneNumber.normalize(phone);
        email = EmailAddress.normalize(email);
    }

    ContactDetails toContactDetails() {
        return new ContactDetails(new PhoneNumber(phone), new EmailAddress(email));
    }

    /** Sin datos personales: Spring registra las peticiones en DEBUG. */
    @Override
    public String toString() {
        return "ContactRequest[]";
    }
}
