package com.example.bankaccount.domain;

import java.util.Locale;
import java.util.random.RandomGenerator;

/** Número de tarjeta completo. No debe guardarse ni registrarse en logs. */
public record CardNumber(String value) {

    private static final String FICTITIOUS_PREFIX = "999999";
    private static final String FORMAT = "[0-9]{16}";
    private static final int RANDOM_PART_BOUND = 1_000_000_000;
    private static final int LAST_DIGITS = 4;

    public CardNumber {
        // El mensaje omite el valor: podría ser un número real y acabar en un log.
        if (value == null || !value.matches(FORMAT) || luhnSum(value) % 10 != 0) {
            throw new IllegalArgumentException("Número de tarjeta no válido");
        }
    }

    public static CardNumber random(RandomGenerator random) {
        String payload = FICTITIOUS_PREFIX + String.format(Locale.ROOT, "%09d", random.nextInt(RANDOM_PART_BOUND));
        return new CardNumber(payload + checkDigit(payload));
    }

    public String lastFour() {
        return value.substring(value.length() - LAST_DIGITS);
    }

    public static String mask(String lastFour) {
        return "**** **** **** " + lastFour;
    }

    @Override
    public String toString() {
        return mask(lastFour());
    }

    private static int checkDigit(String payload) {
        return (10 - luhnSum(payload + "0") % 10) % 10;
    }

    private static int luhnSum(String digits) {
        int sum = 0;
        for (int i = 0; i < digits.length(); i++) {
            int digit = digits.charAt(digits.length() - 1 - i) - '0';
            sum += i % 2 == 0 ? digit : doubled(digit);
        }
        return sum;
    }

    private static int doubled(int digit) {
        int result = digit * 2;
        return result > 9 ? result - 9 : result;
    }
}
