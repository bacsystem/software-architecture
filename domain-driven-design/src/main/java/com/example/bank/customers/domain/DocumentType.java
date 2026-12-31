package com.example.bank.customers.domain;

import java.util.regex.Pattern;

/** Tipo de documento de identidad y su formato, ya normalizado. */
public enum DocumentType {
    DNI("[0-9]{8}"),
    CE("[A-Z0-9]{9,12}"),
    PASSPORT("[A-Z0-9]{6,12}");

    private final Pattern format;

    DocumentType(String format) {
        this.format = Pattern.compile(format);
    }

    public boolean accepts(String number) {
        return format.matcher(number).matches();
    }
}
