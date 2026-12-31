package com.example.bank.customers.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bank.customers.CustomerDirectory;
import com.example.bank.customers.CustomerReactivated;
import com.example.bank.customers.CustomerSummary;
import com.example.bank.customers.CustomerSuspended;
import com.example.bank.customers.domain.ContactDetails;
import com.example.bank.customers.domain.Customer;
import com.example.bank.customers.domain.CustomerRule;
import com.example.bank.customers.domain.CustomerStatus;
import com.example.bank.customers.domain.DocumentType;
import com.example.bank.customers.domain.EmailAddress;
import com.example.bank.customers.domain.FullName;
import com.example.bank.customers.domain.IdentityDocument;
import com.example.bank.customers.domain.PhoneNumber;
import com.example.bank.shared.BusinessRule;
import com.example.bank.shared.BusinessRuleException;
import com.example.bank.shared.NotFoundException;
import com.example.bank.support.Concurrently;
import com.example.bank.support.IntegrationTest;
import com.example.bank.support.TestCustomers;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.IllegalTransactionStateException;

@IntegrationTest
@RecordApplicationEvents
class CustomerServiceIT {

    private static final FullName ANA = new FullName("Ana", "Pérez");
    private static final ContactDetails CONTACT = contact("+51987654321", "ana@example.com");

    @Autowired
    CustomerService service;

    @Autowired
    CustomerDirectory directory;

    @Autowired
    ApplicationEvents events;

    @Test
    void registersACustomerAndReadsItBack() {
        IdentityDocument document = dni();

        Customer created = service.register(document, ANA, CONTACT);

        Customer found = service.get(created.id().value());
        assertThat(found.document()).isEqualTo(document);
        assertThat(found.name()).isEqualTo(ANA);
        assertThat(found.contact()).isEqualTo(CONTACT);
        assertThat(found.status()).isEqualTo(CustomerStatus.ACTIVE);
        assertThat(found.createdAt()).isEqualTo(created.createdAt());
    }

    @Test
    void rejectsARepeatedDocumentWithoutChangingTheCustomer() {
        IdentityDocument document = dni();
        Customer first = service.register(document, ANA, CONTACT);

        assertAlreadyExists(() -> service.register(document, new FullName("Otra", "Persona"),
                contact("+51911111111", "otra@example.com")));

        Customer stored = service.get(first.id().value());
        assertThat(stored.name()).isEqualTo(ANA);
        assertThat(stored.contact()).isEqualTo(CONTACT);
        assertThat(service.register(new IdentityDocument(DocumentType.PASSPORT, document.number()), ANA, CONTACT).id())
                .isNotEqualTo(first.id());
    }

    @ParameterizedTest
    @EnumSource(DocumentType.class)
    void createsOnlyOneCustomerFromSimultaneousRequests(DocumentType type) throws Exception {
        String number = TestCustomers.nextDni() + (type == DocumentType.CE ? "0" : "");
        IdentityDocument document = new IdentityDocument(type, number);
        Callable<BusinessRule> register = () -> {
            try {
                service.register(document, ANA, CONTACT);
                return null;
            } catch (BusinessRuleException e) {
                return e.rule();
            }
        };

        List<BusinessRule> results = Concurrently.run(Collections.nCopies(10, register));

        assertThat(results).filteredOn(Objects::isNull).hasSize(1);
        assertThat(results).filteredOn(CustomerRule.CUSTOMER_ALREADY_EXISTS::equals).hasSize(9);
    }

    @Test
    void storesTheNewContact() {
        UUID id = service.register(dni(), ANA, CONTACT).id().value();
        ContactDetails changed = contact("+51911111111", "nueva@example.com");

        service.changeContact(id, changed);

        assertThat(service.get(id).contact()).isEqualTo(changed);
        assertThat(service.get(id).name()).isEqualTo(ANA);
    }

    @Test
    void suspendsAndReactivatesPublishingOneEventPerChange() {
        UUID id = service.register(dni(), ANA, CONTACT).id().value();

        service.suspend(id);
        service.suspend(id);
        assertThat(service.get(id).status()).isEqualTo(CustomerStatus.SUSPENDED);
        service.reactivate(id);
        service.reactivate(id);

        assertThat(service.get(id).status()).isEqualTo(CustomerStatus.ACTIVE);
        assertThat(events.stream(CustomerSuspended.class)).extracting(CustomerSuspended::customerId).containsExactly(id);
        assertThat(events.stream(CustomerReactivated.class)).extracting(CustomerReactivated::customerId)
                .containsExactly(id);
    }

    @Test
    void rejectsUnknownCustomers() {
        UUID unknown = UUID.randomUUID();

        assertNotFound(() -> service.get(unknown));
        assertNotFound(() -> service.changeContact(unknown, CONTACT));
        assertNotFound(() -> service.suspend(unknown));
        assertNotFound(() -> service.reactivate(unknown));
        assertThat(directory.find(unknown)).isEmpty();
    }

    @Test
    void theDirectoryPublishesOnlyWhatOtherContextsNeed() {
        UUID id = service.register(dni(), ANA, CONTACT).id().value();
        assertThat(directory.find(id)).contains(new CustomerSummary(id, "Ana Pérez", true));

        service.suspend(id);

        assertThat(directory.find(id)).contains(new CustomerSummary(id, "Ana Pérez", false));
    }

    // Sin transacción, el bloqueo se soltaría al volver y no protegería nada.
    @Test
    void theDirectoryNeedsATransactionToLock() {
        assertThatExceptionOfType(IllegalTransactionStateException.class)
                .isThrownBy(() -> directory.findLocked(UUID.randomUUID()));
    }

    private static IdentityDocument dni() {
        return new IdentityDocument(DocumentType.DNI, TestCustomers.nextDni());
    }

    private static ContactDetails contact(String phone, String email) {
        return new ContactDetails(new PhoneNumber(phone), new EmailAddress(email));
    }

    private static void assertAlreadyExists(ThrowingCallable operation) {
        assertThatExceptionOfType(BusinessRuleException.class).isThrownBy(operation)
                .satisfies(e -> assertThat(e.rule()).isEqualTo(CustomerRule.CUSTOMER_ALREADY_EXISTS));
    }

    private static void assertNotFound(ThrowingCallable operation) {
        assertThatExceptionOfType(NotFoundException.class).isThrownBy(operation)
                .satisfies(e -> assertThat(e.code()).isEqualTo("CUSTOMER_NOT_FOUND"));
    }
}
