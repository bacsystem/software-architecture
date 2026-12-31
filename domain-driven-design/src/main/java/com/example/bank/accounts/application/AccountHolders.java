package com.example.bank.accounts.application;

import com.example.bank.accounts.domain.AccountHolder;
import java.util.UUID;

/** Lo que Cuentas necesita saber de los clientes, dicho con sus propias palabras. */
public interface AccountHolders {

    String CUSTOMER_NOT_FOUND = "CUSTOMER_NOT_FOUND";

    /**
     * Devuelve al cliente como titular. Falla si no existe o está suspendido, e impide que lo suspendan hasta que
     * termine la transacción.
     */
    AccountHolder requireAbleToOpen(UUID customerId);

    void requireExisting(UUID customerId);
}
