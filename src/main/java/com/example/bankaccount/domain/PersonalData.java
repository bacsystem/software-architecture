package com.example.bankaccount.domain;

import java.util.Locale;

/** Normalización y enmascarado de los datos personales de un cliente. */
public final class PersonalData {

    /** Celular peruano ya normalizado. */
    public static final String PHONE_PATTERN = "\\+519[0-9]{8}";

    private static final int VISIBLE_CHARACTERS = 3;
    private static final int NATIONAL_PHONE_LENGTH = 9;

    private PersonalData() {
    }

    public static String normalizeDocument(String number) {
        return number == null ? null : number.strip().toUpperCase(Locale.ROOT);
    }

    /** Añade +51 solo a los celulares válidos; el resto queda igual para que lo rechace la validación. */
    public static String normalizePhone(String phone) {
        if (phone == null) {
            return null;
        }
        String compact = phone.replaceAll("[\\s-]", "");
        return compact.matches("9[0-9]{8}") ? "+51" + compact : compact;
    }

    public static String maskDocument(String number) {
        int hidden = number.length() - VISIBLE_CHARACTERS;
        return "*".repeat(hidden) + number.substring(hidden);
    }

    public static String maskPhone(String phone) {
        return maskDocument(phone.substring(phone.length() - NATIONAL_PHONE_LENGTH));
    }

    public static String maskEmail(String email) {
        // La parte local puede llevar una @ entre comillas y empezar por un carácter de dos unidades UTF-16.
        return email.substring(0, email.offsetByCodePoints(0, 1)) + "***" + email.substring(email.lastIndexOf('@'));
    }
}
