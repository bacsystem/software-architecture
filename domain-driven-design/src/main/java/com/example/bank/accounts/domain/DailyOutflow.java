package com.example.bank.accounts.domain;

import java.time.LocalDate;

/** Dinero que ha salido de una cuenta en su último día con salidas. */
public record DailyOutflow(LocalDate day, Money amount) {

    public static DailyOutflow none(Currency currency) {
        return new DailyOutflow(LocalDate.EPOCH, Money.zero(currency));
    }

    /** Un día posterior empieza de cero. Uno anterior no: si el reloj se atrasa, el límite no se renueva. */
    public DailyOutflow plus(LocalDate today, Money outflow) {
        return today.isAfter(day) ? new DailyOutflow(today, outflow) : new DailyOutflow(day, amount.plus(outflow));
    }
}
