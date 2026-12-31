package com.example.bank.accounts.domain;

import java.util.List;

/** Historial de movimientos. Solo se añade. */
public interface MovementRepository {

    /** Devuelve el movimiento con su id. */
    Movement add(Movement movement);

    /** Los más recientes primero. La primera página es la 0. */
    Page findByAccount(AccountId id, int page, int size);

    record Page(List<Movement> items, int page, int size, long totalItems) {
    }
}
