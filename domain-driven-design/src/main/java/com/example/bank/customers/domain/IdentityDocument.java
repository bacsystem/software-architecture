package com.example.bank.customers.domain;

import java.util.Locale;
import java.util.Objects;

/** Documento que identifica a una persona. No se repite entre clientes. */
public record IdentityDocument(DocumentType type, String number) {

    public IdentityDocument {
        Objects.requireNonNull(type);
        if (number == null || !type.accepts(number)) {
            throw new IllegalArgumentException("El número no tiene el formato de su tipo de documento");
        }
    }

    public static String normalize(String number) {
        return number == null ? null : TypedText.stripSpaces(number).toUpperCase(Locale.ROOT);
    }

    public String masked() {
        return TypedText.mask(number);
    }

    /** Sin el número, para que no llegue al log. */
    @Override
    public String toString() {
        return "IdentityDocument[type=" + type + "]";
    }
}
