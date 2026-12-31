package com.example.bankaccount.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bankaccount.support.IntegrationTest;
import com.example.bankaccount.support.TestCustomers;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

@IntegrationTest
@Transactional
class PersistenceIT {

    private static final Instant NOW = Instant.parse("2026-12-27T15:04:05Z");

    @Autowired
    AccountRepository accounts;

    @Autowired
    CustomerRepository customers;

    @Autowired
    MovementRepository movements;

    @Test
    void storesAccountsWithConsecutiveNumbers() {
        long first = accounts.nextAccountNumber();
        long second = accounts.nextAccountNumber();
        Account saved = accounts.saveAndFlush(new Account(second, customer(), Currency.USD, NOW));

        assertThat(second).isEqualTo(first + 1);
        assertThat(accounts.findByIdForUpdate(saved.getId())).contains(saved);
    }

    @Test
    void returnsMovementsNewestFirst() {
        Account account = accounts.save(new Account(accounts.nextAccountNumber(), customer(), Currency.PEN, NOW));
        Movement oldest = movements.save(account.deposit(new BigDecimal("10"), NOW));
        Movement newest = movements.save(account.withdraw(new BigDecimal("4"), NOW));

        assertThat(movements.findByAccountIdOrderByIdDesc(account.getId(), PageRequest.of(0, 10)))
                .containsExactly(newest, oldest);
    }

    private Customer customer() {
        return customers.save(TestCustomers.customer("Ana", "Pérez"));
    }
}
