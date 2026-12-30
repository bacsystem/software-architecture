package com.example.bankaccount.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.application.CardService;
import com.example.bankaccount.application.IssuedCard;
import com.example.bankaccount.domain.Account;
import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.Card;
import com.example.bankaccount.domain.CardNotFoundException;
import com.example.bankaccount.domain.CardNumber;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.support.TestCustomers;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CardController.class)
class CardControllerTest {

    private static final UUID ACCOUNT = UUID.fromString("7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11");
    private static final UUID CARD = UUID.fromString("0f6f7a52-5f0e-4d43-9d0c-2f3f7f6b8a10");
    private static final CardNumber NUMBER = new CardNumber("9999991234567893");

    // Comparado en modo estricto: un campo cardNumber de más haría fallar el test.
    private static final String CARD_JSON = """
            {
              "id": "0f6f7a52-5f0e-4d43-9d0c-2f3f7f6b8a10",
              "accountId": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
              "holderName": "Ana Pérez",
              "maskedNumber": "**** **** **** 7893",
              "expiresOn": "2031-12-31",
              "status": "%s",
              "createdAt": "2026-12-27T15:04:05Z"
            }
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CardService service;

    @Test
    void issuesCardsShowingTheFullNumberOnce() throws Exception {
        given(service.issue(ACCOUNT)).willReturn(new IssuedCard(card(), NUMBER));

        mvc.perform(post("/api/v1/accounts/{id}/cards", ACCOUNT))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/cards/" + CARD))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("""
                        {
                          "id": "0f6f7a52-5f0e-4d43-9d0c-2f3f7f6b8a10",
                          "accountId": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
                          "holderName": "Ana Pérez",
                          "cardNumber": "9999991234567893",
                          "maskedNumber": "**** **** **** 7893",
                          "expiresOn": "2031-12-31",
                          "status": "ACTIVE",
                          "createdAt": "2026-12-27T15:04:05Z"
                        }
                        """, JsonCompareMode.STRICT));
    }

    @Test
    void keepsTheFullNumberOutOfLogs() {
        IssuedCard issued = new IssuedCard(card(), NUMBER);

        assertThat(issued.toString()).doesNotContain(NUMBER.value());
        assertThat(IssuedCardResponse.from(issued).toString()).doesNotContain(NUMBER.value());
    }

    @Test
    void returnsCardsWithoutTheFullNumber() throws Exception {
        given(service.get(CARD)).willReturn(card());
        given(service.list(ACCOUNT)).willReturn(List.of(card()));

        mvc.perform(get("/api/v1/cards/{id}", CARD))
                .andExpect(status().isOk())
                .andExpect(content().json(CARD_JSON.formatted("ACTIVE"), JsonCompareMode.STRICT));
        mvc.perform(get("/api/v1/accounts/{id}/cards", ACCOUNT))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"items\": [%s]}".formatted(CARD_JSON.formatted("ACTIVE")),
                        JsonCompareMode.STRICT));
    }

    @Test
    void changesTheStatus() throws Exception {
        Card blocked = card();
        blocked.block();
        Card cancelled = card();
        cancelled.cancel();
        given(service.block(CARD)).willReturn(blocked);
        given(service.unblock(CARD)).willReturn(card());
        given(service.cancel(CARD)).willReturn(cancelled);

        expectStatus("block", "BLOCKED");
        expectStatus("unblock", "ACTIVE");
        expectStatus("cancel", "CANCELLED");
    }

    @Test
    void reportsUnknownAccounts() throws Exception {
        given(service.issue(ACCOUNT)).willThrow(new AccountNotFoundException(ACCOUNT));
        given(service.list(ACCOUNT)).willThrow(new AccountNotFoundException(ACCOUNT));

        expectError("POST", "/api/v1/accounts/" + ACCOUNT + "/cards", 404, "ACCOUNT_NOT_FOUND");
        expectError("GET", "/api/v1/accounts/" + ACCOUNT + "/cards", 404, "ACCOUNT_NOT_FOUND");
    }

    @Test
    void reportsUnknownCards() throws Exception {
        CardNotFoundException notFound = new CardNotFoundException(CARD);
        given(service.get(CARD)).willThrow(notFound);
        given(service.block(CARD)).willThrow(notFound);
        given(service.unblock(CARD)).willThrow(notFound);
        given(service.cancel(CARD)).willThrow(notFound);

        expectError("GET", "/api/v1/cards/" + CARD, 404, "CARD_NOT_FOUND");
        for (String action : List.of("block", "unblock", "cancel")) {
            expectError("POST", "/api/v1/cards/" + CARD + "/" + action, 404, "CARD_NOT_FOUND");
        }
    }

    @Test
    void reportsBusinessRules() throws Exception {
        given(service.issue(ACCOUNT)).willThrow(new BusinessRuleException(Rule.ACTIVE_CARD_EXISTS));
        given(service.block(CARD)).willThrow(new BusinessRuleException(Rule.CARD_CANCELLED));
        given(service.unblock(CARD)).willThrow(new BusinessRuleException(Rule.CARD_CANCELLED));

        expectError("POST", "/api/v1/accounts/" + ACCOUNT + "/cards", 422, "ACTIVE_CARD_EXISTS");
        expectError("POST", "/api/v1/cards/" + CARD + "/block", 422, "CARD_CANCELLED");
        expectError("POST", "/api/v1/cards/" + CARD + "/unblock", 422, "CARD_CANCELLED");
    }

    @ParameterizedTest
    @CsvSource({
            "POST,/api/v1/accounts/abc/cards",
            "GET,/api/v1/accounts/abc/cards",
            "GET,/api/v1/cards/abc",
            "POST,/api/v1/cards/abc/block",
            "POST,/api/v1/cards/abc/unblock",
            "POST,/api/v1/cards/abc/cancel"})
    void rejectsMalformedIds(String method, String path) throws Exception {
        expectError(method, path, 400, "VALIDATION_ERROR");
        verifyNoInteractions(service);
    }

    private void expectStatus(String action, String expected) throws Exception {
        mvc.perform(post("/api/v1/cards/{id}/{action}", CARD, action))
                .andExpect(status().isOk())
                .andExpect(content().json(CARD_JSON.formatted(expected), JsonCompareMode.STRICT));
    }

    private void expectError(String method, String path, int status, String code) throws Exception {
        mvc.perform(request(HttpMethod.valueOf(method), path))
                .andExpect(status().is(status))
                .andExpect(jsonPath("$.code").value(code));
    }

    private static Card card() {
        Instant now = Instant.parse("2026-12-27T15:04:05Z");
        Account account = new Account(1, TestCustomers.customer("Ana", "Pérez"), Currency.PEN, now);
        ReflectionTestUtils.setField(account, "id", ACCOUNT);
        Card card = new Card(account, NUMBER, "fingerprint", now);
        ReflectionTestUtils.setField(card, "id", CARD);
        return card;
    }
}
