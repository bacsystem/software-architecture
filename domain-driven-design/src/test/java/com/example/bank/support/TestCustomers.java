package com.example.bank.support;

import com.example.bank.customers.application.CustomerService;
import com.example.bank.customers.domain.ContactDetails;
import com.example.bank.customers.domain.DocumentType;
import com.example.bank.customers.domain.EmailAddress;
import com.example.bank.customers.domain.FullName;
import com.example.bank.customers.domain.IdentityDocument;
import com.example.bank.customers.domain.PhoneNumber;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.stereotype.Component;

/** Clientes ficticios. Cada uno usa un DNI distinto dentro de la ejecución. */
@Component
public class TestCustomers {

    private static final AtomicInteger NEXT_DNI = new AtomicInteger(10_000_000);

    private final CustomerService service;

    TestCustomers(CustomerService service) {
        this.service = service;
    }

    public static String nextDni() {
        return Integer.toString(NEXT_DNI.getAndIncrement());
    }

    /** Cuerpo de POST /customers. */
    public static String json(String dni, String firstNames, String lastNames) {
        return """
                {"documentType": "DNI", "documentNumber": "%s", "firstNames": "%s", "lastNames": "%s",
                 "phone": "987654321", "email": "cliente@example.com"}
                """.formatted(dni, firstNames, lastNames);
    }

    /** Registra a Ana Pérez con un DNI nuevo y devuelve su id. */
    public UUID register() {
        return service.register(new IdentityDocument(DocumentType.DNI, nextDni()), new FullName("Ana", "Pérez"),
                new ContactDetails(new PhoneNumber("+51987654321"), new EmailAddress("cliente@example.com")))
                .id().value();
    }
}
