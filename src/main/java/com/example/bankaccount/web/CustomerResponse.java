package com.example.bankaccount.web;

import com.example.bankaccount.domain.Customer;
import com.example.bankaccount.domain.PersonalData;
import java.time.Instant;
import java.util.UUID;

record CustomerResponse(UUID id, String documentType, String maskedDocumentNumber, String firstNames,
        String lastNames, String maskedPhone, String maskedEmail, Instant createdAt) {

    static CustomerResponse from(Customer customer) {
        return new CustomerResponse(customer.getId(), customer.getDocumentType().name(),
                PersonalData.maskDocument(customer.getDocumentNumber()), customer.getFirstNames(),
                customer.getLastNames(), PersonalData.maskPhone(customer.getPhone()),
                PersonalData.maskEmail(customer.getEmail()), customer.getCreatedAt());
    }
}
