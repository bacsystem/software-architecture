package com.example.bank.customers.web;

import com.example.bank.customers.domain.ContactDetails;
import com.example.bank.customers.domain.DocumentType;
import com.example.bank.customers.domain.EmailAddress;
import com.example.bank.customers.domain.FullName;
import com.example.bank.customers.domain.IdentityDocument;
import com.example.bank.customers.domain.PhoneNumber;
import com.example.bank.shared.web.TextOnlyDeserializer;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.annotation.JsonDeserialize;

@ValidDocument
record CreateCustomerRequest(
        @NotNull(message = "Es obligatorio")
        @Pattern(regexp = "DNI|CE|PASSPORT", message = "Debe ser DNI, CE o PASSPORT")
        @Schema(example = "DNI")
        String documentType,

        @NotNull(message = "Es obligatorio")
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        @Schema(example = "00000003")
        String documentNumber,

        @NotNull(message = "Es obligatorio")
        @Pattern(regexp = FullName.PATTERN, message = NAME_MESSAGE)
        @Size(max = FullName.MAX_FIRST_NAMES, message = "Admite {max} caracteres como máximo")
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        @Schema(example = "Ana")
        String firstNames,

        @NotNull(message = "Es obligatorio")
        @Pattern(regexp = FullName.PATTERN, message = NAME_MESSAGE)
        @Size(max = FullName.MAX_LAST_NAMES, message = "Admite {max} caracteres como máximo")
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        @Schema(example = "Pérez")
        String lastNames,

        @NotNull(message = "Es obligatorio")
        @ValidPhone
        @Schema(pattern = ValidPhone.INPUT_PATTERN, example = "987654321")
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        String phone,

        @NotNull(message = "Es obligatorio")
        @ValidEmail
        @Schema(example = "ana@example.com")
        String email) {

    private static final String NAME_MESSAGE =
            "Debe tener alguna letra o número y no admite caracteres de control";

    CreateCustomerRequest {
        documentNumber = IdentityDocument.normalize(documentNumber);
        firstNames = FullName.normalize(firstNames);
        lastNames = FullName.normalize(lastNames);
        phone = PhoneNumber.normalize(phone);
        email = EmailAddress.normalize(email);
    }

    IdentityDocument toDocument() {
        return new IdentityDocument(DocumentType.valueOf(documentType), documentNumber);
    }

    FullName toFullName() {
        return new FullName(firstNames, lastNames);
    }

    ContactDetails toContactDetails() {
        return new ContactDetails(new PhoneNumber(phone), new EmailAddress(email));
    }

    /** Sin datos personales: Spring registra las peticiones en DEBUG. */
    @Override
    public String toString() {
        return "CreateCustomerRequest[]";
    }
}
