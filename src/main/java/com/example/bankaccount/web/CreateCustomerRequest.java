package com.example.bankaccount.web;

import com.example.bankaccount.application.NewCustomer;
import com.example.bankaccount.domain.DocumentType;
import com.example.bankaccount.domain.PersonalData;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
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
        @Pattern(regexp = VALID_NAME, message = NAME_MESSAGE)
        @Size(max = 50, message = "Admite 50 caracteres como máximo")
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        @Schema(example = "Ana")
        String firstNames,

        @NotNull(message = "Es obligatorio")
        @Pattern(regexp = VALID_NAME, message = NAME_MESSAGE)
        @Size(max = 60, message = "Admite 60 caracteres como máximo")
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        @Schema(example = "Pérez")
        String lastNames,

        @NotNull(message = "Es obligatorio")
        @ValidPhone
        @Schema(pattern = ValidPhone.INPUT_PATTERN, example = "987654321")
        @JsonDeserialize(using = TextOnlyDeserializer.class)
        String phone,

        @NotNull(message = "Es obligatorio")
        @Email(message = ContactRequest.EMAIL_MESSAGE)
        @Pattern(regexp = ContactRequest.EMAIL_TEXT, message = ContactRequest.EMAIL_MESSAGE)
        @Size(max = 254, message = "Admite 254 caracteres como máximo")
        @Schema(example = "ana@example.com")
        String email) {

    // PostgreSQL no puede guardar el carácter nulo ni los sustitutos Unicode sueltos.
    private static final String VALID_NAME = "(?=.*[\\p{L}\\p{N}])[^\\p{Cc}\\p{Cs}]*";
    private static final String NAME_MESSAGE =
            "Debe tener alguna letra o número y no admite caracteres de control";

    CreateCustomerRequest {
        documentNumber = PersonalData.normalizeDocument(documentNumber);
        firstNames = PersonalData.stripSpaces(firstNames);
        lastNames = PersonalData.stripSpaces(lastNames);
        phone = PersonalData.normalizePhone(phone);
        email = PersonalData.stripSpaces(email);
    }

    NewCustomer toNewCustomer() {
        return new NewCustomer(DocumentType.valueOf(documentType), documentNumber, firstNames, lastNames,
                phone, email);
    }

    /** Sin datos personales: Spring registra las peticiones en DEBUG. */
    @Override
    public String toString() {
        return "CreateCustomerRequest[]";
    }
}
