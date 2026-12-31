package com.example.bank.accounts.infrastructure;

import com.example.bank.accounts.domain.Currency;
import java.math.BigDecimal;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("accounts")
record AccountsProperties(@DefaultValue Map<Currency, BigDecimal> dailyLimit) {
}
