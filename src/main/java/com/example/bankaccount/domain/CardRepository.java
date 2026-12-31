package com.example.bankaccount.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface CardRepository extends JpaRepository<Card, UUID> {

    /** Lee la tarjeta y bloquea su fila hasta que termine la transacción. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Card c where c.id = :id")
    Optional<Card> findByIdForUpdate(UUID id);

    boolean existsByAccountIdAndStatusNot(UUID accountId, CardStatus status);

    boolean existsByNumberFingerprint(String numberFingerprint);

    List<Card> findByAccountIdOrderByCreatedAtDescIdDesc(UUID accountId);
}
