package com.example.bank.cards.application;

import com.example.bank.cards.domain.CardholderName;
import java.util.UUID;

/** Lo que Tarjetas necesita saber de las cuentas, dicho con sus propias palabras. */
public interface CardAccounts {

    String ACCOUNT_NOT_FOUND = "ACCOUNT_NOT_FOUND";

    /**
     * Devuelve el nombre que llevará la tarjeta. Falla si la cuenta no existe, está congelada o cerrada, y la reserva
     * hasta que termine la transacción: ni cambia de estado ni recibe dos tarjetas a la vez.
     */
    CardholderName requireAbleToHaveCards(UUID accountId);

    void requireExisting(UUID accountId);
}
