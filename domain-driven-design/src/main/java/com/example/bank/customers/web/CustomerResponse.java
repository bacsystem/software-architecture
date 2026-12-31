package com.example.bank.customers.web;

import com.example.bank.customers.domain.Customer;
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
        @Schema(example = "ACTIVE") String status,
        Instant createdAt) {

    static CustomerResponse from(Customer customer) {
        return new CustomerResponse(customer.id().value(), customer.document().type().name(),
                customer.document().masked(), customer.name().firstNames(), customer.name().lastNames(),
                customer.contact().phone().masked(), customer.contact().email().masked(),
                customer.status().name(), customer.createdAt());
    }
}
