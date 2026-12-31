package com.example.bank.customers.domain;

/** Nombres y apellidos de una persona. */
public record FullName(String firstNames, String lastNames) {

    /** Alguna letra o número. PostgreSQL no puede guardar el carácter nulo ni los sustitutos Unicode sueltos. */
    public static final String PATTERN = "(?=.*[\\p{L}\\p{N}])[^\\p{Cc}\\p{Cs}]*";
    public static final int MAX_FIRST_NAMES = 50;
    public static final int MAX_LAST_NAMES = 60;

    public FullName {
        requireValid(firstNames, MAX_FIRST_NAMES);
        requireValid(lastNames, MAX_LAST_NAMES);
    }

    private static void requireValid(String name, int maxLength) {
        if (name == null || name.length() > maxLength || !name.matches(PATTERN)) {
            throw new IllegalArgumentException("Nombre no válido");
        }
    }

    public static String normalize(String name) {
        return TypedText.stripSpaces(name);
    }

    public String value() {
        return firstNames + " " + lastNames;
    }

    /** Sin el nombre, para que no llegue al log. */
    @Override
    public String toString() {
        return "FullName[]";
    }
}
