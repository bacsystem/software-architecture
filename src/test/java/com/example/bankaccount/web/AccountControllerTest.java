package com.example.bankaccount.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.application.AccountService;
import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.domain.CustomerNotFoundException;
import com.example.bankaccount.support.TestCustomers;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(AccountController.class)
class AccountControllerTest {

    private static final UUID ID = UUID.fromString("7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11");

    private static final UUID CUSTOMER = UUID.fromString("3d2f7c1e-8b0a-4f55-9a53-1c7e2b9d4f60");

    private static final String ACCOUNT_JSON = """
            {
              "id": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
              "accountNumber": "00000000000001",
              "holderName": "Ana Pérez",
              "currency": "PEN",
              "balance": "0.00",
              "createdAt": "2026-12-27T15:04:05Z"
            }
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    AccountService service;

    @Test
    void opensAccountsForACustomerIgnoringTheHolderName() throws Exception {
        given(service.open(CUSTOMER, Currency.PEN)).willReturn(account());

        open("{\"customerId\": \"%s\", \"holderName\": \"Otra\", \"currency\": \"PEN\"}".formatted(CUSTOMER))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/accounts/" + ID))
                .andExpect(content().json(ACCOUNT_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void requiresAnExistingCustomer() throws Exception {
        given(service.open(CUSTOMER, Currency.PEN)).willThrow(new CustomerNotFoundException(CUSTOMER));

        open("{\"holderName\": \"Ana Pérez\", \"currency\": \"PEN\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("customerId"));
        open("{\"customerId\": \"abc\", \"currency\": \"PEN\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("customerId"));
        open("{\"customerId\": \"%s\", \"currency\": \"PEN\"}".formatted(CUSTOMER))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CUSTOMER_NOT_FOUND"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ", \"currency\": \"EUR\"", ", \"currency\": \"pen\""})
    void rejectsInvalidCurrencies(String currency) throws Exception {
        open("{\"customerId\": \"%s\"%s}".formatted(CUSTOMER, currency))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("currency"));
        verify(service, never()).open(any(), any());
    }

    @Test
    void returnsAccounts() throws Exception {
        given(service.get(ID)).willReturn(account());

        mvc.perform(get("/api/v1/accounts/{id}", ID))
                .andExpect(status().isOk())
                .andExpect(content().json(ACCOUNT_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void rejectsUnknownAndMalformedIds() throws Exception {
        given(service.get(ID)).willThrow(new AccountNotFoundException(ID));

        mvc.perform(get("/api/v1/accounts/{id}", ID))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
        mvc.perform(get("/api/v1/accounts/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    private ResultActions open(String body) throws Exception {
        return mvc.perform(post("/api/v1/accounts").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static Account account() {
        Account account = new Account(1, TestCustomers.customer("Ana", "Pérez"), Currency.PEN,
                Instant.parse("2026-12-27T15:04:05Z"));
        ReflectionTestUtils.setField(account, "id", ID);
        return account;
    }
}
