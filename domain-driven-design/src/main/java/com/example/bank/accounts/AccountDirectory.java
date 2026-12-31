package com.example.bank.accounts;

import java.util.Optional;
import java.util.UUID;

/** Consulta de cuentas para los demás contextos. */
public interface AccountDirectory {

    Optional<AccountSummary> find(UUID accountId);

    /** Como {@link #find}, y reserva la cuenta hasta que termine la transacción, que debe existir. */
    Optional<AccountSummary> findLocked(UUID accountId);
}
