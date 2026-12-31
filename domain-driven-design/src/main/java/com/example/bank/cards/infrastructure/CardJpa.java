package com.example.bank.cards.infrastructure;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface CardJpa extends JpaRepository<CardEntity, UUID> {

    /** Recién emitida, sin motivos de bloqueo. Devuelve las filas insertadas: 1, o 0 si la huella ya existe. */
    @Modifying
    @Query(value = """
            insert into cards.card (id, account_id, holder_name, last_four, number_fingerprint, expires_on,
                                    created_at)
            values (:id, :accountId, :holderName, :lastFour, :fingerprint, :expiresOn, :createdAt)
            on conflict (number_fingerprint) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(UUID id, UUID accountId, String holderName, String lastFour, String fingerprint,
            LocalDate expiresOn, Instant createdAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CardEntity c where c.id = :id")
    Optional<CardEntity> findForUpdate(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CardEntity c where c.accountId = :accountId and c.cancelledAt is null")
    Optional<CardEntity> findOpenForUpdate(UUID accountId);

    boolean existsByAccountIdAndCancelledAtIsNull(UUID accountId);

    List<CardEntity> findByAccountIdOrderByCreatedAtDescIdDesc(UUID accountId);
}
