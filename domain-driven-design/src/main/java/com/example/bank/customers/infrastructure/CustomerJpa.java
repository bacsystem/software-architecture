package com.example.bank.customers.infrastructure;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

interface CustomerJpa extends JpaRepository<CustomerEntity, UUID> {

    /** Devuelve las filas insertadas: 1, o 0 si el documento ya existe. */
    @Modifying
    @Query(value = """
            insert into customers.customer (id, document_type, document_number, first_names, last_names,
                                            phone, email, status, created_at)
            values (:id, :documentType, :documentNumber, :firstNames, :lastNames, :phone, :email, :status, :createdAt)
            on conflict (document_type, document_number) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(UUID id, String documentType, String documentNumber, String firstNames, String lastNames,
            String phone, String email, String status, Instant createdAt);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CustomerEntity c where c.id = :id")
    Optional<CustomerEntity> findForUpdate(UUID id);

    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select c from CustomerEntity c where c.id = :id")
    Optional<CustomerEntity> findForShare(UUID id);
}
