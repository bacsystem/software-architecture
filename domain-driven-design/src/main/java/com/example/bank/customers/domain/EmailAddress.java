package com.example.bank.customers.domain;

/** Correo electrónico. La API comprueba además el formato completo. */
public record EmailAddress(String value) {

    /** PostgreSQL no puede guardar el carácter nulo ni los sustitutos Unicode sueltos. */
    public static final String ALLOWED_CHARACTERS = "[^\\p{Cc}\\p{Cs}]+";
    public static final int MAX_LENGTH = 254;

    public EmailAddress {
        if (value == null || value.length() > MAX_LENGTH || !value.matches(ALLOWED_CHARACTERS)
                || value.lastIndexOf('@') < 1) {
            throw new IllegalArgumentException("Correo no válido");
        }
    }

    public static String normalize(String email) {
        return TypedText.stripSpaces(email);
    }

    /** Muestra la primera letra, salvo si la parte local no tiene más: quedaría el correo completo a la vista. */
    public String masked() {
        // La parte local puede llevar una @ entre comillas y empezar por un carácter de dos unidades UTF-16.
        int at = value.lastIndexOf('@');
        int visible = value.offsetByCodePoints(0, 1);
        return (visible < at ? value.substring(0, visible) : "") + "***" + value.substring(at);
    }

    /** Sin el correo, para que no llegue al log. */
    @Override
    public String toString() {
        return "EmailAddress[]";
    }
}
