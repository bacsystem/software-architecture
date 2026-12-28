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
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
    void opensAccountsTrimmingTheHolderName() throws Exception {
        given(service.open("Ana Pérez", Currency.PEN)).willReturn(account());

        open("{\"holderName\": \"  Ana Pérez \", \"currency\": \"PEN\"}")
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/accounts/" + ID))
                .andExpect(content().json(ACCOUNT_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void acceptsHolderNamesOf120Characters() throws Exception {
        String name = "a".repeat(120);
        given(service.open(name, Currency.USD)).willReturn(account());

        open("{\"holderName\": \"%s\", \"currency\": \"USD\"}".formatted(name)).andExpect(status().isCreated());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', value = {
            "{\"currency\": \"PEN\"}                          | holderName",
            "{\"holderName\": \"   \", \"currency\": \"PEN\"} | holderName",
            "{\"holderName\": \"Ana\\u0000X\", \"currency\": \"PEN\"} | holderName",
            "{\"holderName\": \"Ana\\nX\", \"currency\": \"PEN\"} | holderName",
            "{\"holderName\": \"Ana\\ud800\", \"currency\": \"PEN\"} | holderName",
            "{\"holderName\": \"\\u00a0\", \"currency\": \"PEN\"} | holderName",
            "{\"holderName\": \"\\u200b\", \"currency\": \"PEN\"} | holderName",
            "{\"holderName\": \"Ana\"}                        | currency",
            "{\"holderName\": \"Ana\", \"currency\": \"EUR\"} | currency",
            "{\"holderName\": \"Ana\", \"currency\": \"pen\"} | currency"})
    void rejectsInvalidRequests(String body, String field) throws Exception {
        open(body).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value(field));
        verify(service, never()).open(any(), any());
    }

    @Test
    void rejectsHolderNamesOver120Characters() throws Exception {
        open("{\"holderName\": \"%s\", \"currency\": \"PEN\"}".formatted("a".repeat(121)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("holderName"));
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
        Account account = new Account(1, "Ana Pérez", Currency.PEN, Instant.parse("2026-12-27T15:04:05Z"));
        ReflectionTestUtils.setField(account, "id", ID);
        return account;
    }
}
