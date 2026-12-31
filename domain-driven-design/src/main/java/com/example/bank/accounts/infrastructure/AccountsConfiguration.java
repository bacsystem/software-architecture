package com.example.bank.accounts.infrastructure;

import com.example.bank.accounts.domain.DailyLimitPolicy;
import com.example.bank.accounts.domain.FundsTransfer;
import java.time.ZoneId;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Crea las piezas del dominio, que no conoce Spring. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AccountsProperties.class)
class AccountsConfiguration {

    private static final ZoneId BANK_ZONE = ZoneId.of("America/Lima");

    @Bean
    DailyLimitPolicy dailyLimitPolicy(AccountsProperties properties) {
        return new DailyLimitPolicy(properties.dailyLimit(), BANK_ZONE);
    }

    @Bean
    FundsTransfer fundsTransfer() {
        return new FundsTransfer();
    }
}
