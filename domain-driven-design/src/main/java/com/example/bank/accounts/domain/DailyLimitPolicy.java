package com.example.bank.accounts.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/** Cuánto dinero puede salir de una cuenta en un día, y cuándo empieza ese día. */
public final class DailyLimitPolicy {

    private final Map<Currency, Money> limits = new EnumMap<>(Currency.class);
    private final ZoneId zone;

    /** Exige un importe válido para cada moneda. */
    public DailyLimitPolicy(Map<Currency, BigDecimal> limits, ZoneId zone) {
        for (Currency currency : Currency.values()) {
            this.limits.put(currency, Money.forOperation(limits.get(currency), currency));
        }
        this.zone = Objects.requireNonNull(zone);
    }

    Money limitFor(Currency currency) {
        return limits.get(currency);
    }

    LocalDate dayOf(Instant at) {
        return LocalDate.ofInstant(at, zone);
    }
}
