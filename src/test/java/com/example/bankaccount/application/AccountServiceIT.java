package com.example.bankaccount.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.support.IntegrationTest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class AccountServiceIT {

    @Autowired
    AccountService service;

    @Test
    void opensAnEmptyAccountAndReadsItBack() {
        Account opened = service.open("Ana Pérez", Currency.USD);

        Account found = service.get(opened.getId());

        assertThat(found.getAccountNumber()).matches("[0-9]{14}").isEqualTo(opened.getAccountNumber());
        assertThat(found.getHolderName()).isEqualTo("Ana Pérez");
        assertThat(found.getCurrency()).isEqualTo(Currency.USD);
        assertThat(found.getBalance()).isEqualTo("0.00");
        assertThat(found.getCreatedAt()).isEqualTo(opened.getCreatedAt());
        assertThat(service.movements(opened.getId(), 0, 20)).isEmpty();
    }

    @Test
    void rejectsUnknownAccounts() {
        UUID unknown = UUID.randomUUID();

        assertThatExceptionOfType(AccountNotFoundException.class).isThrownBy(() -> service.get(unknown));
        assertThatExceptionOfType(AccountNotFoundException.class)
                .isThrownBy(() -> service.movements(unknown, 0, 20));
    }
}
