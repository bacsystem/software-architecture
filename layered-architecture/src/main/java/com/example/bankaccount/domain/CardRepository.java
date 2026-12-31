package com.example.bankaccount.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CardRepository extends JpaRepository<Card, UUID> {

    /** Lee la tarjeta y bloquea su fila hasta que termine la transacción. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Card c where c.id = :id")
    Optional<Card> findByIdForUpdate(UUID id);

    boolean existsByAccountIdAndStatusNot(UUID accountId, CardStatus status);

    /** Guarda la tarjeta salvo que su huella ya exista. Devuelve las filas insertadas: 1 o 0. */
    @Modifying
    @Query(value = """
            insert into card (id, account_id, holder_name, last_four, number_fingerprint,
                              expires_on, status, created_at)
            values (:#{#card.id}, :#{#card.accountId}, :#{#card.holderName}, :#{#card.lastFour},
                    :#{#card.numberFingerprint}, :#{#card.expiresOn}, :#{#card.status.name()},
                    :#{#card.createdAt})
            on conflict (number_fingerprint) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(Card card);

    List<Card> findByAccountIdOrderByCreatedAtDescIdDesc(UUID accountId);
}
