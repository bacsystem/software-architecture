package com.example.bankaccount.support;

import com.example.bankaccount.domain.Customer;
import com.example.bankaccount.domain.DocumentType;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

/** Clientes ficticios. Cada uno usa un DNI distinto dentro de la ejecución. */
public final class TestCustomers {

    private static final AtomicInteger NEXT_DNI = new AtomicInteger(10_000_000);

    private TestCustomers() {
    }

    public static String nextDni() {
        return Integer.toString(NEXT_DNI.getAndIncrement());
    }

    public static Customer customer(String firstNames, String lastNames) {
        return new Customer(DocumentType.DNI, nextDni(), firstNames, lastNames, "+51987654321",
                "cliente@example.com", Instant.parse("2026-12-30T15:04:05Z"));
    }

    /** Cuerpo de POST /customers. */
    public static String json(String dni, String firstNames, String lastNames) {
        return """
                {"documentType": "DNI", "documentNumber": "%s", "firstNames": "%s", "lastNames": "%s",
                 "phone": "987654321", "email": "cliente@example.com"}
                """.formatted(dni, firstNames, lastNames);
    }
}
