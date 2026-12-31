package com.example.bank.customers.infrastructure;

import com.example.bank.customers.domain.ContactDetails;
import com.example.bank.customers.domain.Customer;
import com.example.bank.customers.domain.CustomerId;
import com.example.bank.customers.domain.CustomerStatus;
import com.example.bank.customers.domain.DocumentType;
import com.example.bank.customers.domain.EmailAddress;
import com.example.bank.customers.domain.FullName;
import com.example.bank.customers.domain.IdentityDocument;
import com.example.bank.customers.domain.PhoneNumber;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Fila de un cliente. Las reglas están en {@link Customer}; esta clase solo traduce a columnas. */
@Entity
@Table(schema = "customers", name = "customer")
class CustomerEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "document_type", nullable = false, updatable = false, length = 8)
    private DocumentType documentType;

    @Column(name = "document_number", nullable = false, updatable = false, length = 12)
    private String documentNumber;

    @Column(name = "first_names", nullable = false, updatable = false, length = 50)
    private String firstNames;

    @Column(name = "last_names", nullable = false, updatable = false, length = 60)
    private String lastNames;

    @Column(nullable = false, length = 16)
    private String phone;

    @Column(nullable = false, length = 254)
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 9)
    private CustomerStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected CustomerEntity() {
    }

    CustomerEntity(UUID id, DocumentType documentType, String documentNumber, String firstNames, String lastNames,
            String phone, String email, CustomerStatus status, Instant createdAt) {
        this.id = id;
        this.documentType = documentType;
        this.documentNumber = documentNumber;
        this.firstNames = firstNames;
        this.lastNames = lastNames;
        this.phone = phone;
        this.email = email;
        this.status = status;
        this.createdAt = createdAt;
    }

    static CustomerEntity from(Customer customer) {
        return new CustomerEntity(customer.id().value(), customer.document().type(), customer.document().number(),
                customer.name().firstNames(), customer.name().lastNames(), customer.contact().phone().value(),
                customer.contact().email().value(), customer.status(), customer.createdAt());
    }

    Customer toDomain() {
        return Customer.restore(new CustomerId(id), new IdentityDocument(documentType, documentNumber),
                new FullName(firstNames, lastNames),
                new ContactDetails(new PhoneNumber(phone), new EmailAddress(email)), status, createdAt);
    }
}
