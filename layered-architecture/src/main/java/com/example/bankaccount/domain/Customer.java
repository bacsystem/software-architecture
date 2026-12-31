package com.example.bankaccount.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Persona titular de cuentas. Solo cambian su celular y su correo. */
@Entity
@Table(name = "customer")
public class Customer {

    // Sin @GeneratedValue: el alta usa INSERT ... ON CONFLICT y necesita el id antes de guardar.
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

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Customer() {
    }

    public Customer(DocumentType documentType, String documentNumber, String firstNames, String lastNames,
            String phone, String email, Instant createdAt) {
        this.id = UUID.randomUUID();
        this.documentType = documentType;
        this.documentNumber = documentNumber;
        this.firstNames = firstNames;
        this.lastNames = lastNames;
        this.phone = phone;
        this.email = email;
        this.createdAt = createdAt;
    }

    /** Nombre que se copia en las cuentas al abrirlas. */
    public String holderName() {
        return firstNames + " " + lastNames;
    }

    public void changeContact(String phone, String email) {
        this.phone = phone;
        this.email = email;
    }

    public UUID getId() {
        return id;
    }

    public DocumentType getDocumentType() {
        return documentType;
    }

    public String getDocumentNumber() {
        return documentNumber;
    }

    public String getFirstNames() {
        return firstNames;
    }

    public String getLastNames() {
        return lastNames;
    }

    public String getPhone() {
        return phone;
    }

    public String getEmail() {
        return email;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /** Sin datos personales, para que no lleguen al log. */
    @Override
    public String toString() {
        return "Customer[id=" + id + "]";
    }
}
