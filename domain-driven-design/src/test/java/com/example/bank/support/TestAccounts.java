package com.example.bank.support;

import com.example.bank.accounts.application.AccountService;
import com.example.bank.accounts.application.MoneyService;
import com.example.bank.accounts.domain.Currency;
import java.math.BigDecimal;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Cuentas ficticias. */
@Component
public class TestAccounts {

    private final TestCustomers customers;
    private final AccountService accounts;
    private final MoneyService money;

    TestAccounts(TestCustomers customers, AccountService accounts, MoneyService money) {
        this.customers = customers;
        this.accounts = accounts;
        this.money = money;
    }

    /** Abre una cuenta a un cliente nuevo y deposita el importe, salvo que sea 0. Devuelve su id. */
    public UUID open(String currency, String deposit) {
        return openFor(customers.register(), currency, deposit);
    }

    public UUID openFor(UUID customerId, String currency, String deposit) {
        UUID id = accounts.open(customerId, Currency.valueOf(currency)).id().value();
        BigDecimal amount = new BigDecimal(deposit);
        if (amount.signum() > 0) {
            money.deposit(id, amount);
        }
        return id;
    }
}
