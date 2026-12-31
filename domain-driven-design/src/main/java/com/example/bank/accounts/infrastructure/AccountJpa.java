package com.example.bank.accounts.infrastructure;

import com.example.bank.accounts.domain.Currency;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

/** Las consultas que bloquean varias filas las ordenan por id: es lo que evita los interbloqueos. */
interface AccountJpa extends JpaRepository<AccountEntity, UUID> {

    @Query(value = "select nextval('accounts.account_number_seq')", nativeQuery = true)
    long nextNumber();

    List<AccountEntity> findByHolderIdOrderByCreatedAtDescIdDesc(UUID holderId);

    @Query("select a.currency from AccountEntity a where a.id = :id")
    Currency findCurrency(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AccountEntity a where a.id = :id")
    Optional<AccountEntity> findForUpdate(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AccountEntity a where a.id in :ids order by a.id")
    List<AccountEntity> findAllForUpdate(Collection<UUID> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AccountEntity a where a.holderId = :holderId and a.closedAt is null order by a.id")
    List<AccountEntity> findOpenForUpdate(UUID holderId);
}
