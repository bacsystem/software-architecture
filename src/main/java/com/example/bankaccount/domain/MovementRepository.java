package com.example.bankaccount.domain;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MovementRepository extends JpaRepository<Movement, Long> {

    Page<Movement> findByAccountIdOrderByIdDesc(UUID accountId, Pageable pageable);
}
