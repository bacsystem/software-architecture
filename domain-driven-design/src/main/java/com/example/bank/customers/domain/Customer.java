package com.example.bank.customers.domain;

import com.example.bank.customers.CustomerReactivated;
import com.example.bank.customers.CustomerSuspended;
import com.example.bank.shared.AggregateRoot;
import java.time.Instant;

/** Persona que el banco conoce. Su documento y su nombre no cambian. */
public final class Customer extends AggregateRoot {

    private final CustomerId id;
    private final IdentityDocument document;
    private final FullName name;
    private final Instant createdAt;
    private ContactDetails contact;
    private CustomerStatus status;

    private Customer(CustomerId id, IdentityDocument document, FullName name, ContactDetails contact,
            CustomerStatus status, Instant createdAt) {
        this.id = id;
        this.document = document;
        this.name = name;
        this.contact = contact;
        this.status = status;
        this.createdAt = createdAt;
    }

    public static Customer register(IdentityDocument document, FullName name, ContactDetails contact, Instant at) {
        return new Customer(CustomerId.random(), document, name, contact, CustomerStatus.ACTIVE, at);
    }

    /** Reconstruye un cliente guardado. */
    public static Customer restore(CustomerId id, IdentityDocument document, FullName name, ContactDetails contact,
            CustomerStatus status, Instant createdAt) {
        return new Customer(id, document, name, contact, status, createdAt);
    }

    public void suspend(Instant at) {
        if (status == CustomerStatus.SUSPENDED) {
            return;
        }
        status = CustomerStatus.SUSPENDED;
        register(new CustomerSuspended(id.value(), at));
    }

    public void reactivate(Instant at) {
        if (status == CustomerStatus.ACTIVE) {
            return;
        }
        status = CustomerStatus.ACTIVE;
        register(new CustomerReactivated(id.value(), at));
    }

    public void changeContact(ContactDetails contact) {
        this.contact = contact;
    }

    public CustomerId id() {
        return id;
    }

    public IdentityDocument document() {
        return document;
    }

    public FullName name() {
        return name;
    }

    public ContactDetails contact() {
        return contact;
    }

    public CustomerStatus status() {
        return status;
    }

    public Instant createdAt() {
        return createdAt;
    }

    /** Sin datos personales, para que no lleguen al log. */
    @Override
    public String toString() {
        return "Customer[id=" + id.value() + ", status=" + status + "]";
    }
}
