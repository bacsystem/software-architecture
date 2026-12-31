package com.example.bankaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import org.junit.jupiter.api.Test;

class CustomerTest {

    private static final Instant NOW = Instant.parse("2026-12-30T15:04:05Z");

    private final Customer customer = new Customer(DocumentType.DNI, "12345678", "Ana María", "Pérez Soto",
            "+51987654321", "ana@example.com", NOW);

    @Test
    void joinsTheNamesForTheAccountHolder() {
        assertThat(customer.getId()).isNotNull();
        assertThat(customer.holderName()).isEqualTo("Ana María Pérez Soto");
    }

    @Test
    void changesOnlyTheContact() {
        customer.changeContact("+51911111111", "nueva@example.com");

        assertThat(customer.getPhone()).isEqualTo("+51911111111");
        assertThat(customer.getEmail()).isEqualTo("nueva@example.com");
        assertThat(customer.getDocumentNumber()).isEqualTo("12345678");
        assertThat(customer.holderName()).isEqualTo("Ana María Pérez Soto");
    }

    @Test
    void neverPrintsPersonalData() {
        assertThat(customer.toString()).contains(customer.getId().toString())
                .doesNotContain("12345678", "987654321", "ana@example.com");
    }
}
