package com.example.bank.customers.domain;

/** Texto escrito por una persona. */
final class TypedText {

    private static final int VISIBLE_CHARACTERS = 3;

    private TypedText() {
    }

    /** Como strip(), pero quita también los espacios de no separación, habituales al copiar y pegar. */
    static String stripSpaces(String text) {
        if (text == null) {
            return null;
        }
        int start = 0;
        int end = text.length();
        while (start < end && isSpace(text.charAt(start))) {
            start++;
        }
        while (end > start && isSpace(text.charAt(end - 1))) {
            end--;
        }
        return text.substring(start, end);
    }

    private static boolean isSpace(char character) {
        return Character.isWhitespace(character) || Character.isSpaceChar(character);
    }

    /** Deja a la vista solo los últimos caracteres. */
    static String mask(String text) {
        int hidden = text.length() - VISIBLE_CHARACTERS;
        return "*".repeat(hidden) + text.substring(hidden);
    }
}
