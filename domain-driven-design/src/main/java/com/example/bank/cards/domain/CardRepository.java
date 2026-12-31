package com.example.bank.cards.domain;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Colección de tarjetas. Los métodos lock reservan lo que leen hasta que termine la transacción. */
public interface CardRepository {

    /** Guarda una tarjeta recién emitida. Devuelve false, sin guardarla, si su huella ya existe. */
    boolean add(Card card);

    void save(Card card);

    Optional<Card> find(CardId id);

    Optional<Card> lock(CardId id);

    /** La tarjeta vigente de la cuenta, si tiene. */
    Optional<Card> lockOpenOf(UUID accountId);

    boolean hasOpenCard(UUID accountId);

    /** Las más recientes primero. */
    List<Card> findByAccount(UUID accountId);
}
