package com.example.bank.customers.domain;

/** Celular peruano con su prefijo, como +51987654321. */
public record PhoneNumber(String value) {

    private static final int NATIONAL_LENGTH = 9;

    public PhoneNumber {
        if (value == null || !isValid(value)) {
            throw new IllegalArgumentException("Celular no válido");
        }
    }

    public static boolean isValid(String normalized) {
        return normalized.matches("\\+519[0-9]{8}");
    }

    /** Añade +51 solo a los celulares válidos; el resto queda igual para que lo rechace la validación. */
    public static String normalize(String phone) {
        if (phone == null) {
            return null;
        }
        String compact = phone.replaceAll("[\\s\\p{Z}-]", "");
        return compact.matches("9[0-9]{8}") ? "+51" + compact : compact;
    }

    public String masked() {
        return TypedText.mask(value.substring(value.length() - NATIONAL_LENGTH));
    }

    /** Sin el número, para que no llegue al log. */
    @Override
    public String toString() {
        return "PhoneNumber[]";
    }
}
