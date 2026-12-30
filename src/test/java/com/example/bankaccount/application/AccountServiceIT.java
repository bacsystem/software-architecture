package com.example.bankaccount.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.AccountRepository;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.domain.CustomerNotFoundException;
import com.example.bankaccount.domain.CustomerRepository;
import com.example.bankaccount.support.IntegrationTest;
import com.example.bankaccount.support.TestCustomers;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

@IntegrationTest
class AccountServiceIT {

    @Autowired
    AccountService service;

    @Autowired
    AccountRepository accounts;

    @Autowired
    CustomerRepository customers;

    @Test
    void opensAccountsInTheNameOfTheCustomer() {
        UUID customer = customers.save(TestCustomers.customer("Ana", "Pérez")).getId();

        Account opened = service.open(customer, Currency.USD);

        Account found = service.get(opened.getId());
        assertThat(found.getCustomerId()).isEqualTo(customer);
        assertThat(found.getHolderName()).isEqualTo("Ana Pérez");
        assertThat(found.getAccountNumber()).matches("[0-9]{14}").isEqualTo(opened.getAccountNumber());
        assertThat(found.getCurrency()).isEqualTo(Currency.USD);
        assertThat(found.getBalance()).isEqualTo("0.00");
        assertThat(found.getCreatedAt()).isEqualTo(opened.getCreatedAt());
        assertThat(service.movements(opened.getId(), 0, 20)).isEmpty();
    }

    @Test
    void listsOnlyTheAccountsOfTheCustomerNewestFirst() {
        UUID ana = customers.save(TestCustomers.customer("Ana", "Pérez")).getId();
        UUID luis = customers.save(TestCustomers.customer("Luis", "Soto")).getId();
        assertThat(service.listByCustomer(ana)).isEmpty();

        UUID first = service.open(ana, Currency.PEN).getId();
        service.open(luis, Currency.PEN);
        UUID second = service.open(ana, Currency.PEN).getId();

        assertThat(service.listByCustomer(ana)).extracting(Account::getId).containsExactly(second, first);
    }

    @Test
    void doesNotOpenAccountsForUnknownCustomers() {
        UUID unknown = UUID.randomUUID();
        long before = accounts.count();

        assertThatExceptionOfType(CustomerNotFoundException.class)
                .isThrownBy(() -> service.open(unknown, Currency.PEN));
        assertThatExceptionOfType(CustomerNotFoundException.class)
                .isThrownBy(() -> service.listByCustomer(unknown));
        assertThat(accounts.count()).isEqualTo(before);
    }

    @Test
    void rejectsUnknownAccounts() {
        UUID unknown = UUID.randomUUID();

        assertThatExceptionOfType(AccountNotFoundException.class).isThrownBy(() -> service.get(unknown));
        assertThatExceptionOfType(AccountNotFoundException.class)
                .isThrownBy(() -> service.movements(unknown, 0, 20));
    }
}
