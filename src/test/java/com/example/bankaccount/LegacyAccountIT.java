package com.example.bankaccount;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bankaccount.application.AccountService;
import com.example.bankaccount.application.CardService;
import com.example.bankaccount.application.MoneyService;
import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.domain.CustomerRepository;
import com.example.bankaccount.support.IntegrationTest;
import com.example.bankaccount.support.TestCustomers;
import java.math.BigDecimal;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.Configuration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Cuentas abiertas antes de V3, sin cliente. */
@IntegrationTest
@Import(LegacyAccountIT.MigrationWithExistingAccount.class)
class LegacyAccountIT {

    private static final UUID LEGACY = UUID.fromString("11111111-1111-4111-8111-111111111111");

    @TestConfiguration(proxyBeanMethods = false)
    static class MigrationWithExistingAccount {

        @Bean
        FlywayMigrationStrategy migrateWithAnExistingAccount() {
            return flyway -> {
                Configuration configuration = flyway.getConfiguration();
                Flyway.configure().configuration(configuration).target("2").load().migrate();
                JdbcTemplate jdbc = new JdbcTemplate(configuration.getDataSource());
                jdbc.update("""
                        insert into account (id, account_number, holder_name, currency, balance, created_at)
                        values (?, '90000000000001', 'Titular Antiguo', 'PEN', 10, now())
                        """, LEGACY);
                jdbc.update("""
                        insert into movement (account_id, type, amount, balance_after, created_at)
                        values (?, 'DEPOSIT', 10, 10, now())
                        """, LEGACY);
                flyway.migrate();
            };
        }
    }

    @Autowired
    AccountService accounts;

    @Autowired
    MoneyService money;

    @Autowired
    CardService cards;

    @Autowired
    CustomerRepository customers;

    @Test
    void accountsOpenedBeforeCustomersKeepWorking() {
        Account account = accounts.get(LEGACY);
        assertThat(account.getHolderName()).isEqualTo("Titular Antiguo");
        assertThat(account.getAccountNumber()).isEqualTo("90000000000001");
        assertThat(account.getBalance()).isEqualTo("10.00");

        UUID owner = customers.save(TestCustomers.customer("Ana", "Pérez")).getId();
        UUID other = accounts.open(owner, Currency.PEN).getId();
        money.deposit(LEGACY, new BigDecimal("20"));
        money.withdraw(LEGACY, new BigDecimal("5"));
        money.transfer(LEGACY, other, new BigDecimal("10"));
        money.transfer(other, LEGACY, new BigDecimal("4"));

        assertThat(accounts.get(LEGACY).getBalance()).isEqualTo("19.00");
        assertThat(accounts.movements(LEGACY, 0, 20).getTotalElements()).isEqualTo(5);
        assertThat(cards.issue(LEGACY).card().getHolderName()).isEqualTo("Titular Antiguo");
        assertThat(accounts.listByCustomer(owner)).extracting(Account::getId).containsExactly(other);
    }
}
