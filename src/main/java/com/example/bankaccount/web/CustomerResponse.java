package com.example.bankaccount.web;

import com.example.bankaccount.domain.Customer;
import com.example.bankaccount.domain.PersonalData;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;

record CustomerResponse(
        UUID id,
        @Schema(example = "DNI") String documentType,
        @Schema(example = "*****003") String maskedDocumentNumber,
        @Schema(example = "Ana") String firstNames,
        @Schema(example = "Pérez") String lastNames,
        @Schema(example = "******321") String maskedPhone,
        @Schema(example = "a***@example.com") String maskedEmail,
        Instant createdAt) {

    static CustomerResponse from(Customer customer) {
        return new CustomerResponse(customer.getId(), customer.getDocumentType().name(),
                PersonalData.maskDocument(customer.getDocumentNumber()), customer.getFirstNames(),
                customer.getLastNames(), PersonalData.maskPhone(customer.getPhone()),
                PersonalData.maskEmail(customer.getEmail()), customer.getCreatedAt());
    }
}
