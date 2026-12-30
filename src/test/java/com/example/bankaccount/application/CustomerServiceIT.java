package com.example.bankaccount.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.catchThrowable;

import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.Customer;
import com.example.bankaccount.domain.CustomerNotFoundException;
import com.example.bankaccount.domain.CustomerRepository;
import com.example.bankaccount.domain.DocumentType;
import com.example.bankaccount.support.IntegrationTest;
import com.example.bankaccount.support.TestCustomers;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.DataIntegrityViolationException;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class CustomerServiceIT {

    @Autowired
    CustomerService service;

    @Autowired
    CustomerRepository customers;

    @Test
    void createsACustomerAndReadsItBack() {
        String dni = TestCustomers.nextDni();

        Customer created = service.create(data(DocumentType.DNI, dni));

        Customer found = service.get(created.getId());
        assertThat(found.getDocumentType()).isEqualTo(DocumentType.DNI);
        assertThat(found.getDocumentNumber()).isEqualTo(dni);
        assertThat(found.holderName()).isEqualTo("Ana Pérez");
        assertThat(found.getPhone()).isEqualTo("+51987654321");
        assertThat(found.getEmail()).isEqualTo("ana@example.com");
        assertThat(found.getCreatedAt()).isEqualTo(created.getCreatedAt());
    }

    @Test
    void rejectsARepeatedDocumentWithoutChangingTheCustomer() {
        String dni = TestCustomers.nextDni();
        Customer first = service.create(data(DocumentType.DNI, dni));

        assertAlreadyExists(() -> service.create(
                new NewCustomer(DocumentType.DNI, dni, "Otra", "Persona", "+51911111111", "otra@example.com")));

        Customer stored = service.get(first.getId());
        assertThat(stored.holderName()).isEqualTo("Ana Pérez");
        assertThat(stored.getPhone()).isEqualTo("+51987654321");
        assertThat(service.create(data(DocumentType.PASSPORT, dni)).getId()).isNotEqualTo(first.getId());
    }

    @Test
    void createsOnlyOneCustomerFromSimultaneousRequests() throws Exception {
        NewCustomer data = data(DocumentType.DNI, TestCustomers.nextDni());
        Callable<Rule> create = () -> {
            try {
                service.create(data);
                return null;
            } catch (BusinessRuleException e) {
                return e.rule();
            }
        };

        List<Rule> results = runTogether(Collections.nCopies(10, create));

        assertThat(results).filteredOn(Objects::isNull).hasSize(1);
        assertThat(results).filteredOn(Rule.CUSTOMER_ALREADY_EXISTS::equals).hasSize(9);
    }

    @Test
    void storesTheNewContact() {
        UUID id = service.create(data(DocumentType.DNI, TestCustomers.nextDni())).getId();

        service.changeContact(id, "+51911111111", "nueva@example.com");

        Customer stored = service.get(id);
        assertThat(stored.getPhone()).isEqualTo("+51911111111");
        assertThat(stored.getEmail()).isEqualTo("nueva@example.com");
        assertThat(stored.holderName()).isEqualTo("Ana Pérez");
    }

    @Test
    void rejectsUnknownCustomers() {
        UUID unknown = UUID.randomUUID();

        assertThatExceptionOfType(CustomerNotFoundException.class).isThrownBy(() -> service.get(unknown));
        assertThatExceptionOfType(CustomerNotFoundException.class)
                .isThrownBy(() -> service.changeContact(unknown, "+51911111111", "nueva@example.com"));
    }

    // PostgreSQL añade la fila completa al detalle de un CHECK fallido.
    @Test
    void databaseErrorsDoNotRevealPersonalData(CapturedOutput output) {
        Customer invalid = new Customer(DocumentType.DNI, "SECRETO9", "Ana", "Pérez", "+51987654321",
                "privado@example.com", Instant.now());

        Throwable error = catchThrowable(() -> customers.saveAndFlush(invalid));

        assertThat(error).isInstanceOf(DataIntegrityViolationException.class);
        StringWriter trace = new StringWriter();
        error.printStackTrace(new PrintWriter(trace));
        assertThat(trace.toString() + output).doesNotContain("SECRETO9", "987654321", "privado@example.com");
    }

    private static NewCustomer data(DocumentType type, String number) {
        return new NewCustomer(type, number, "Ana", "Pérez", "+51987654321", "ana@example.com");
    }

    private static void assertAlreadyExists(ThrowingCallable operation) {
        assertThatExceptionOfType(BusinessRuleException.class).isThrownBy(operation)
                .satisfies(e -> assertThat(e.rule()).isEqualTo(Rule.CUSTOMER_ALREADY_EXISTS));
    }

    private static <T> List<T> runTogether(List<Callable<T>> tasks) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(tasks.size());
        try {
            List<Future<T>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(executor.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            executor.shutdownNow();
        }
    }
}
