package com.example.bankaccount.web;

import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.application.AccountService;
import com.example.bankaccount.application.MoneyService;
import com.example.bankaccount.application.Transfer;
import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.domain.Movement;
import com.example.bankaccount.support.TestCustomers;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest({MovementController.class, TransferController.class})
class MoneyControllersTest {

    private static final UUID SOURCE = UUID.fromString("7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11");
    private static final UUID TARGET = UUID.fromString("e52f3a0c-4f55-4c0c-9b8e-3a7d6e1b9c33");
    private static final UUID TRANSFER = UUID.fromString("c1a4f7de-2f0b-4a53-8a55-5f1f6f0f7a22");
    private static final Instant NOW = Instant.parse("2026-12-27T15:04:05Z");

    private static final String MOVEMENT_JSON = """
            {
              "id": 1,
              "accountId": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
              "type": "DEPOSIT",
              "amount": "150.00",
              "balanceAfter": "150.00",
              "transferId": null,
              "createdAt": "2026-12-27T15:04:05Z"
            }
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    MoneyService money;

    @MockitoBean
    AccountService accounts;

    @Test
    void deposits() throws Exception {
        given(money.deposit(SOURCE, new BigDecimal("150.00"))).willReturn(movement());

        send("/api/v1/accounts/" + SOURCE + "/deposits", "{\"amount\": \"150\"}")
                .andExpect(status().isCreated())
                .andExpect(content().json(MOVEMENT_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void withdraws() throws Exception {
        given(money.withdraw(SOURCE, new BigDecimal("150.50"))).willReturn(movement());

        send("/api/v1/accounts/" + SOURCE + "/withdrawals", "{\"amount\": \"150.5\"}")
                .andExpect(status().isCreated());
    }

    @Test
    void transfers() throws Exception {
        given(money.transfer(SOURCE, TARGET, new BigDecimal("50.00"))).willReturn(
                new Transfer(TRANSFER, SOURCE, TARGET, new BigDecimal("50.00"), Currency.PEN, NOW));

        transfer("\"50.00\"")
                .andExpect(status().isCreated())
                .andExpect(content().json("""
                        {
                          "transferId": "c1a4f7de-2f0b-4a53-8a55-5f1f6f0f7a22",
                          "sourceAccountId": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
                          "targetAccountId": "e52f3a0c-4f55-4c0c-9b8e-3a7d6e1b9c33",
                          "amount": "50.00",
                          "currency": "PEN",
                          "createdAt": "2026-12-27T15:04:05Z"
                        }
                        """, JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "150", "150.5", "true", "\"\"", "\"0\"", "\"-1\"", "\"1.234\"",
            "\"1e3\"", "\"1000000000000\""})
    void rejectsInvalidAmountsEverywhere(String amount) throws Exception {
        String body = "{\"amount\": " + amount + "}";
        expectValidationError(send("/api/v1/accounts/" + SOURCE + "/deposits", body));
        expectValidationError(send("/api/v1/accounts/" + SOURCE + "/withdrawals", body));
        expectValidationError(transfer(amount));
        verifyNoInteractions(money);
    }

    @Test
    void rejectsTransfersWithMissingOrMalformedAccounts() throws Exception {
        expectValidationError(send("/api/v1/transfers",
                "{\"targetAccountId\": \"" + TARGET + "\", \"amount\": \"1\"}"))
                .andExpect(jsonPath("$.errors[0].field").value("sourceAccountId"));
        expectValidationError(send("/api/v1/transfers",
                "{\"sourceAccountId\": \"" + SOURCE + "\", \"amount\": \"1\"}"))
                .andExpect(jsonPath("$.errors[0].field").value("targetAccountId"));
        expectValidationError(send("/api/v1/transfers",
                "{\"sourceAccountId\": \"abc\", \"targetAccountId\": \"" + TARGET + "\", \"amount\": \"1\"}"))
                .andExpect(jsonPath("$.errors[0].field").value("sourceAccountId"));
        expectValidationError(transfer("1"))
                .andExpect(jsonPath("$.errors[0].field").value("amount"));
    }

    @ParameterizedTest
    @EnumSource(Rule.class)
    void reportsBusinessRules(Rule rule) throws Exception {
        given(money.transfer(SOURCE, TARGET, new BigDecimal("1.00"))).willThrow(new BusinessRuleException(rule));

        transfer("\"1\"").andExpect(status().is(422)).andExpect(jsonPath("$.code").value(rule.name()));
    }

    @Test
    void returnsMovementPagesWithDefaults() throws Exception {
        given(accounts.movements(SOURCE, 0, 20))
                .willReturn(new PageImpl<>(List.of(movement()), PageRequest.of(0, 20), 1));

        mvc.perform(get("/api/v1/accounts/{id}/movements", SOURCE))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"items": [%s], "page": 0, "size": 20, "totalItems": 1, "totalPages": 1}
                        """.formatted(MOVEMENT_JSON), JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @CsvSource({"-1,20,page", "1000001,20,page", "x,20,page", "0,0,size", "0,101,size"})
    void rejectsInvalidPagination(String page, String size, String field) throws Exception {
        expectValidationError(mvc.perform(get("/api/v1/accounts/{id}/movements", SOURCE)
                .param("page", page).param("size", size)))
                .andExpect(jsonPath("$.errors[0].field").value(field));
        verifyNoInteractions(accounts);
    }

    @Test
    void reportsUnknownAccounts() throws Exception {
        given(accounts.movements(SOURCE, 0, 100)).willThrow(new AccountNotFoundException(SOURCE));

        mvc.perform(get("/api/v1/accounts/{id}/movements", SOURCE).param("size", "100"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
    }

    private ResultActions transfer(String amount) throws Exception {
        return send("/api/v1/transfers", """
                {"sourceAccountId": "%s", "targetAccountId": "%s", "amount": %s}
                """.formatted(SOURCE, TARGET, amount));
    }

    private ResultActions send(String path, String body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static ResultActions expectValidationError(ResultActions result) throws Exception {
        return result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    private static Movement movement() {
        Account account = new Account(1, TestCustomers.customer("Ana", "Pérez"), Currency.PEN, NOW);
        ReflectionTestUtils.setField(account, "id", SOURCE);
        Movement movement = account.deposit(new BigDecimal("150"), NOW);
        ReflectionTestUtils.setField(movement, "id", 1L);
        return movement;
    }
}
