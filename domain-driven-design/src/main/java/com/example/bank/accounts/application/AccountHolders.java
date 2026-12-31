package com.example.bank.accounts.application;

import com.example.bank.accounts.domain.Applicant;
import java.util.UUID;

/** Lo que Cuentas necesita saber de los clientes, dicho con sus propias palabras. */
public interface AccountHolders {

    String CUSTOMER_NOT_FOUND = "CUSTOMER_NOT_FOUND";

    /**
     * Devuelve al cliente como solicitante de una cuenta. Falla si no existe, e impide que lo suspendan o reactiven
     * hasta que termine la transacción.
     */
    Applicant lockApplicant(UUID customerId);

    void requireExisting(UUID customerId);
}
