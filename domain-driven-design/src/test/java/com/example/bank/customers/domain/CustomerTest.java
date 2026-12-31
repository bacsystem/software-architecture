package com.example.bank.customers.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bank.customers.CustomerReactivated;
import com.example.bank.customers.CustomerSuspended;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CustomerTest {

    private static final Instant NOW = Instant.parse("2026-12-31T15:00:00Z");

    @Test
    void startsActiveWithoutEvents() {
        Customer customer = ana();

        assertThat(customer.status()).isEqualTo(CustomerStatus.ACTIVE);
        assertThat(customer.pullEvents()).isEmpty();
    }

    @Test
    void suspendingTwicePublishesOnce() {
        Customer customer = ana();

        customer.suspend(NOW);
        customer.suspend(NOW.plusSeconds(1));

        assertThat(customer.status()).isEqualTo(CustomerStatus.SUSPENDED);
        assertThat(customer.pullEvents()).containsExactly(new CustomerSuspended(customer.id().value(), NOW));
    }

    @Test
    void reactivatingPublishesOnlyWhenSuspended() {
        Customer customer = ana();
        customer.reactivate(NOW);
        assertThat(customer.pullEvents()).isEmpty();

        customer.suspend(NOW);
        customer.pullEvents();
        customer.reactivate(NOW);

        assertThat(customer.status()).isEqualTo(CustomerStatus.ACTIVE);
        assertThat(customer.pullEvents()).containsExactly(new CustomerReactivated(customer.id().value(), NOW));
    }

    @Test
    void aSuspendedCustomerCanChangeTheContact() {
        Customer customer = ana();
        customer.suspend(NOW);

        customer.changeContact(new ContactDetails(new PhoneNumber("+51911222333"),
                new EmailAddress("ana.nueva@example.com")));

        assertThat(customer.contact().phone().value()).isEqualTo("+51911222333");
        assertThat(customer.contact().email().value()).isEqualTo("ana.nueva@example.com");
        assertThat(customer.status()).isEqualTo(CustomerStatus.SUSPENDED);
    }

    @Test
    void neverPrintsPersonalData() {
        Customer customer = ana();

        assertThat(customer + " " + customer.document() + customer.name() + customer.contact()
                + customer.contact().phone() + customer.contact().email())
                .doesNotContain("00000001", "987654321", "ana@example.com", "Pérez");
    }

    private static Customer ana() {
        return Customer.register(new IdentityDocument(DocumentType.DNI, "00000001"), new FullName("Ana", "Pérez"),
                new ContactDetails(new PhoneNumber("+51987654321"), new EmailAddress("ana@example.com")), NOW);
    }
}
