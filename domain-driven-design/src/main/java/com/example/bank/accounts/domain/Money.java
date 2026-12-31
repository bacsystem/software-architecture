package com.example.bank.accounts.domain;

import com.example.bank.shared.BusinessRuleException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Dinero en una moneda, con dos decimales y nunca negativo. No se redondea ni se mezclan monedas. */
public record Money(BigDecimal amount, Currency currency) {

    /** Formato de texto del importe de una operación. Sirve también para validar las peticiones. */
    public static final String PATTERN = "(?=.*[1-9])[0-9]{1,12}(\\.[0-9]{1,2})?";

    private static final int SCALE = 2;
    private static final BigDecimal OPERATION_LIMIT = new BigDecimal("1000000000000");

    public Money {
        Objects.requireNonNull(currency);
        if (amount == null || amount.signum() < 0 || amount.stripTrailingZeros().scale() > SCALE) {
            throw invalidAmount();
        }
        amount = amount.setScale(SCALE, RoundingMode.UNNECESSARY);
    }

    public static Money zero(Currency currency) {
        return new Money(BigDecimal.ZERO, currency);
    }

    /** Importe de una operación: mayor que 0 y con 12 dígitos enteros como máximo. */
    public static Money forOperation(BigDecimal amount, Currency currency) {
        Money money = new Money(amount, currency);
        if (money.isZero() || money.amount.compareTo(OPERATION_LIMIT) >= 0) {
            throw invalidAmount();
        }
        return money;
    }

    private static IllegalArgumentException invalidAmount() {
        return new IllegalArgumentException("Importe no válido");
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.add(other.amount), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(amount.subtract(other.amount), currency);
    }

    public boolean isGreaterThan(Money other) {
        requireSameCurrency(other);
        return amount.compareTo(other.amount) > 0;
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    void requireSameCurrency(Money other) {
        if (currency != other.currency) {
            throw new BusinessRuleException(AccountRule.CURRENCY_MISMATCH);
        }
    }

    public String format() {
        return amount.toPlainString();
    }
}
