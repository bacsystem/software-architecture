package com.example.bank.customers.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.example.bank.customers.domain.ContactDetails;
import com.example.bank.customers.domain.Customer;
import com.example.bank.customers.domain.CustomerId;
import com.example.bank.customers.domain.CustomerRepository;
import com.example.bank.customers.domain.CustomerStatus;
import com.example.bank.customers.domain.DocumentType;
import com.example.bank.customers.domain.EmailAddress;
import com.example.bank.customers.domain.FullName;
import com.example.bank.customers.domain.IdentityDocument;
import com.example.bank.customers.domain.PhoneNumber;
import com.example.bank.support.IntegrationTest;
import com.example.bank.support.TestCustomers;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class CustomerPersistenceIT {

    private static final Instant NOW = Instant.parse("2026-12-31T15:04:05.123456Z");

    @Autowired
    CustomerRepository customers;

    @Autowired
    CustomerJpa jpa;

    @Autowired
    TransactionTemplate transaction;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void keepsEveryFieldInARoundTrip() {
        Customer customer = Customer.register(new IdentityDocument(DocumentType.DNI, TestCustomers.nextDni()),
                new FullName("Ana", "Pérez"),
                new ContactDetails(new PhoneNumber("+51987654321"), new EmailAddress("ana@example.com")), NOW);
        ContactDetails changed =
                new ContactDetails(new PhoneNumber("+51911222333"), new EmailAddress("nueva@example.com"));

        transaction.executeWithoutResult(status -> customers.add(customer));
        transaction.executeWithoutResult(status -> {
            Customer stored = customers.lock(customer.id()).orElseThrow();
            stored.changeContact(changed);
            stored.suspend(NOW);
            customers.save(stored);
        });

        Customer found = customers.find(customer.id()).orElseThrow();
        assertThat(found.id()).isEqualTo(customer.id());
        assertThat(found.document()).isEqualTo(customer.document());
        assertThat(found.name()).isEqualTo(customer.name());
        assertThat(found.contact()).isEqualTo(changed);
        assertThat(found.status()).isEqualTo(CustomerStatus.SUSPENDED);
        assertThat(found.createdAt()).isEqualTo(NOW);
        assertThat(found.pullEvents()).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({
        "RUC,      12345678,      +51987654321,  ACTIVE",
        "DNI,      1234567,       +51987654321,  ACTIVE",
        "DNI,      1234567A,      +51987654321,  ACTIVE",
        "CE,       12345678,      +51987654321,  ACTIVE",
        "CE,       ab3456789,     +51987654321,  ACTIVE",
        "PASSPORT, AB123,         +51987654321,  ACTIVE",
        "PASSPORT, AB-1234,       +51987654321,  ACTIVE",
        "DNI,      20000001,      987654321,     ACTIVE",
        "DNI,      20000001,      +51887654321,  ACTIVE",
        "DNI,      20000001,      +519876543210, ACTIVE",
        "DNI,      20000001,      +51987654321,  OTHER"})
    void rejectsInvalidRows(String type, String number, String phone, String status) {
        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insert(type, number, phone, status));
    }

    @Test
    void acceptsEachDocumentTypeAndRejectsRepeatedDocuments() {
        insert("DNI", "20000002", "+51987654321", "ACTIVE");
        insert("CE", "200000020", "+51987654321", "ACTIVE");
        insert("PASSPORT", "20000002", "+51987654321", "SUSPENDED");

        assertThatExceptionOfType(DataIntegrityViolationException.class)
                .isThrownBy(() -> insert("DNI", "20000002", "+51911111111", "ACTIVE"));
    }

    // PostgreSQL añade la fila completa al detalle de un CHECK fallido.
    @Test
    void databaseErrorsDoNotRevealPersonalData(CapturedOutput output) {
        CustomerEntity invalid = new CustomerEntity(CustomerId.random().value(), DocumentType.DNI, "SECRETO9", "Ana",
                "Pérez", "+51987654321", "privado@example.com", CustomerStatus.ACTIVE, NOW);

        Throwable error = catchThrowable(() -> jpa.saveAndFlush(invalid));

        assertThat(error).isInstanceOf(DataIntegrityViolationException.class);
        StringWriter trace = new StringWriter();
        error.printStackTrace(new PrintWriter(trace));
        assertThat(trace.toString() + output).doesNotContain("SECRETO9", "987654321", "privado@example.com");
    }

    private void insert(String type, String number, String phone, String status) {
        jdbc.update("""
                insert into customers.customer (id, document_type, document_number, first_names, last_names,
                                                phone, email, status, created_at)
                values (gen_random_uuid(), ?, ?, 'Ana', 'Pérez', ?, 'ana@example.com', ?, now())
                """, type, number, phone, status);
    }
}
