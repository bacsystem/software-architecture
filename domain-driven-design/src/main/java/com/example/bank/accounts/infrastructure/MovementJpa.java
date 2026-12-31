package com.example.bank.accounts.infrastructure;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

interface MovementJpa extends JpaRepository<MovementEntity, Long> {

    Page<MovementEntity> findByAccountIdOrderByIdDesc(UUID accountId, Pageable pageable);
}
