package com.example.bank.cards.application;

import com.example.bank.cards.domain.LinkedAccount;
import java.util.UUID;

/** Lo que Tarjetas necesita saber de las cuentas, dicho con sus propias palabras. */
public interface CardAccounts {

    String ACCOUNT_NOT_FOUND = "ACCOUNT_NOT_FOUND";

    /**
     * Falla si la cuenta no existe, y la reserva hasta que termine la transacción: ni cambia de estado ni recibe dos
     * tarjetas a la vez.
     */
    LinkedAccount lock(UUID accountId);

    void requireExisting(UUID accountId);
}
