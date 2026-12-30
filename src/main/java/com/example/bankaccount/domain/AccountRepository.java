package com.example.bankaccount.domain;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    /** Lee la cuenta y bloquea su fila hasta que termine la transacción. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(UUID id);

    @Query(value = "select nextval('account_number_seq')", nativeQuery = true)
    long nextAccountNumber();

    List<Account> findByCustomerIdOrderByCreatedAtDescIdDesc(UUID customerId);
}
