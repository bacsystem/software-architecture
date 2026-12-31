package com.example.bankaccount.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Reglas de los importes: mayores que 0, hasta 12 dígitos enteros y 2 decimales. */
public final class Money {

    /** Formato de texto admitido. Sirve también para validar las peticiones. */
    public static final String PATTERN = "(?=.*[1-9])[0-9]{1,12}(\\.[0-9]{1,2})?";

    public static final BigDecimal ZERO = new BigDecimal("0.00");

    private static final int SCALE = 2;
    private static final BigDecimal LIMIT = new BigDecimal("1000000000000");

    private Money() {
    }

    public static BigDecimal parse(String text) {
        if (text == null || !text.matches(PATTERN)) {
            throw new IllegalArgumentException("Importe no válido");
        }
        return requireValid(new BigDecimal(text));
    }

    /** Devuelve el importe con escala 2. Rechaza los no válidos; nunca redondea. */
    public static BigDecimal requireValid(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.compareTo(LIMIT) >= 0
                || amount.stripTrailingZeros().scale() > SCALE) {
            throw new IllegalArgumentException("Importe no válido");
        }
        return amount.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    public static String format(BigDecimal amount) {
        return amount.setScale(SCALE, RoundingMode.UNNECESSARY).toPlainString();
    }
}
