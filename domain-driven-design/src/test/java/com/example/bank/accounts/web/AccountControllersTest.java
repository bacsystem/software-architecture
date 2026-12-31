package com.example.bank.accounts.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bank.accounts.application.AccountService;
import com.example.bank.accounts.application.MoneyService;
import com.example.bank.accounts.domain.Account;
import com.example.bank.accounts.domain.AccountHolder;
import com.example.bank.accounts.domain.AccountId;
import com.example.bank.accounts.domain.AccountNumber;
import com.example.bank.accounts.domain.AccountRule;
import com.example.bank.accounts.domain.Currency;
import com.example.bank.accounts.domain.DailyOutflow;
import com.example.bank.accounts.domain.FreezeReason;
import com.example.bank.accounts.domain.FundsTransfer;
import com.example.bank.accounts.domain.Money;
import com.example.bank.accounts.domain.Movement;
import com.example.bank.accounts.domain.MovementRepository;
import com.example.bank.accounts.domain.MovementType;
import com.example.bank.shared.BusinessRuleException;
import com.example.bank.shared.NotFoundException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest({AccountController.class, HolderAccountsController.class, MovementController.class,
        TransferController.class})
class AccountControllersTest {

    private static final UUID SOURCE = UUID.fromString("7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11");
    private static final UUID TARGET = UUID.fromString("e52f3a0c-4f55-4c0c-9b8e-3a7d6e1b9c33");
    private static final UUID TRANSFER = UUID.fromString("c1a4f7de-2f0b-4a53-8a55-5f1f6f0f7a22");
    private static final UUID CUSTOMER = UUID.fromString("3d2f7c1e-8b0a-4f55-9a53-1c7e2b9d4f60");
    private static final Instant NOW = Instant.parse("2026-12-31T15:04:05Z");
    private static final String ACCOUNT_PATH = "/api/v1/accounts/" + SOURCE;

    // La comparación es estricta: customerId no aparece.
    private static final String ACCOUNT_JSON = """
            {
              "id": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
              "accountNumber": "00000000000001",
              "holderName": "Ana Pérez",
              "currency": "PEN",
              "balance": "0.00",
              "status": "ACTIVE",
              "freezeReasons": [],
              "createdAt": "2026-12-31T15:04:05Z"
            }
            """;

    private static final String MOVEMENT_JSON = """
            {
              "id": 1,
              "accountId": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
              "type": "DEPOSIT",
              "amount": "150.00",
              "balanceAfter": "150.00",
              "transferId": null,
              "createdAt": "2026-12-31T15:04:05Z"
            }
            """;

    @Autowired
    MockMvc mvc;

    @MockitoBean
    MoneyService money;

    @MockitoBean
    AccountService accounts;

    @Test
    void opensAccountsForACustomerIgnoringTheHolderName() throws Exception {
        given(accounts.open(CUSTOMER, Currency.PEN)).willReturn(account());

        open("{\"customerId\": \"%s\", \"holderName\": \"Otra\", \"currency\": \"PEN\"}".formatted(CUSTOMER))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", ACCOUNT_PATH))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json(ACCOUNT_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void requiresAnExistingCustomer() throws Exception {
        given(accounts.open(CUSTOMER, Currency.PEN)).willThrow(customerNotFound());

        expectInvalid(open("{\"holderName\": \"Ana Pérez\", \"currency\": \"PEN\"}"), "customerId");
        expectInvalid(open("{\"customerId\": \"abc\", \"currency\": \"PEN\"}"), "customerId");
        expectCode(open("{\"customerId\": \"%s\", \"currency\": \"PEN\"}".formatted(CUSTOMER)),
                404, "CUSTOMER_NOT_FOUND");
    }

    @Test
    void doesNotOpenAccountsForSuspendedCustomers() throws Exception {
        given(accounts.open(CUSTOMER, Currency.PEN))
                .willThrow(new BusinessRuleException(AccountRule.CUSTOMER_SUSPENDED));

        expectCode(open("{\"customerId\": \"%s\", \"currency\": \"PEN\"}".formatted(CUSTOMER)),
                422, "CUSTOMER_SUSPENDED");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", ", \"currency\": \"EUR\"", ", \"currency\": \"pen\""})
    void rejectsInvalidCurrencies(String currency) throws Exception {
        expectInvalid(open("{\"customerId\": \"%s\"%s}".formatted(CUSTOMER, currency)), "currency");
        verify(accounts, never()).open(any(), any());
    }

    @Test
    void returnsAccounts() throws Exception {
        given(accounts.get(SOURCE)).willReturn(account());

        mvc.perform(get(ACCOUNT_PATH))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json(ACCOUNT_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void showsWhyAnAccountIsFrozen() throws Exception {
        given(accounts.freeze(SOURCE)).willReturn(account(Set.of(FreezeReason.values()), null));
        given(accounts.unfreeze(SOURCE)).willReturn(account(Set.of(FreezeReason.HOLDER_SUSPENDED), null));

        mvc.perform(post(ACCOUNT_PATH + "/freeze"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FROZEN"))
                .andExpect(content().json("{\"freezeReasons\": [\"HOLDER_SUSPENDED\", \"BANK_ORDER\"]}"));
        mvc.perform(post(ACCOUNT_PATH + "/unfreeze"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FROZEN"))
                .andExpect(content().json("{\"freezeReasons\": [\"HOLDER_SUSPENDED\"]}"));
    }

    @Test
    void closesAccounts() throws Exception {
        given(accounts.close(SOURCE)).willReturn(account(Set.of(), NOW));

        mvc.perform(post(ACCOUNT_PATH + "/close"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));
    }

    @Test
    void reportsWhyAnAccountCannotChange() throws Exception {
        given(accounts.freeze(SOURCE)).willThrow(new BusinessRuleException(AccountRule.ACCOUNT_CLOSED));
        given(accounts.unfreeze(SOURCE)).willThrow(new BusinessRuleException(AccountRule.ACCOUNT_CLOSED));
        given(accounts.close(SOURCE)).willThrow(new BusinessRuleException(AccountRule.ACCOUNT_FROZEN),
                new BusinessRuleException(AccountRule.ACCOUNT_NOT_EMPTY));

        expectCode(mvc.perform(post(ACCOUNT_PATH + "/freeze")), 422, "ACCOUNT_CLOSED");
        expectCode(mvc.perform(post(ACCOUNT_PATH + "/unfreeze")), 422, "ACCOUNT_CLOSED");
        expectCode(mvc.perform(post(ACCOUNT_PATH + "/close")), 422, "ACCOUNT_FROZEN");
        expectCode(mvc.perform(post(ACCOUNT_PATH + "/close")), 422, "ACCOUNT_NOT_EMPTY");
    }

    @Test
    void rejectsUnknownAndMalformedIds() throws Exception {
        given(accounts.get(SOURCE)).willThrow(accountNotFound());
        given(accounts.freeze(SOURCE)).willThrow(accountNotFound());
        given(accounts.unfreeze(SOURCE)).willThrow(accountNotFound());
        given(accounts.close(SOURCE)).willThrow(accountNotFound());
        given(accounts.movements(SOURCE, 0, 100)).willThrow(accountNotFound());

        expectCode(mvc.perform(get(ACCOUNT_PATH)), 404, "ACCOUNT_NOT_FOUND");
        expectCode(mvc.perform(get(ACCOUNT_PATH + "/movements").param("size", "100")), 404, "ACCOUNT_NOT_FOUND");
        expectCode(mvc.perform(get("/api/v1/accounts/abc")), 400, "VALIDATION_ERROR");
        for (String action : List.of("/freeze", "/unfreeze", "/close")) {
            expectCode(mvc.perform(post(ACCOUNT_PATH + action)), 404, "ACCOUNT_NOT_FOUND");
            expectCode(mvc.perform(post("/api/v1/accounts/abc" + action)), 400, "VALIDATION_ERROR");
        }
    }

    @Test
    void listsTheAccountsOfACustomer() throws Exception {
        given(accounts.listByHolder(CUSTOMER)).willReturn(List.of(account()), List.of());

        mvc.perform(get("/api/v1/customers/{id}/accounts", CUSTOMER))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json("{\"items\": [%s]}".formatted(ACCOUNT_JSON), JsonCompareMode.STRICT));
        mvc.perform(get("/api/v1/customers/{id}/accounts", CUSTOMER))
                .andExpect(content().json("{\"items\": []}", JsonCompareMode.STRICT));
    }

    @Test
    void doesNotListTheAccountsOfAnUnknownCustomer() throws Exception {
        given(accounts.listByHolder(CUSTOMER)).willThrow(customerNotFound());

        expectCode(mvc.perform(get("/api/v1/customers/{id}/accounts", CUSTOMER)), 404, "CUSTOMER_NOT_FOUND");
        expectCode(mvc.perform(get("/api/v1/customers/abc/accounts")), 400, "VALIDATION_ERROR");
    }

    @Test
    void deposits() throws Exception {
        given(money.deposit(SOURCE, new BigDecimal("150"))).willReturn(movement());

        send(ACCOUNT_PATH + "/deposits", "{\"amount\": \"150\"}")
                .andExpect(status().isCreated())
                .andExpect(content().json(MOVEMENT_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void withdraws() throws Exception {
        given(money.withdraw(SOURCE, new BigDecimal("150.5"))).willReturn(movement());

        send(ACCOUNT_PATH + "/withdrawals", "{\"amount\": \"150.5\"}").andExpect(status().isCreated());
    }

    @Test
    void transfers() throws Exception {
        given(money.transfer(SOURCE, TARGET, new BigDecimal("50.00"))).willReturn(new FundsTransfer.Result(TRANSFER,
                Movement.restore(1, new AccountId(SOURCE), MovementType.TRANSFER_OUT, pen("50"), pen("0"), TRANSFER,
                        NOW),
                Movement.restore(2, new AccountId(TARGET), MovementType.TRANSFER_IN, pen("50"), pen("50"), TRANSFER,
                        NOW)));

        transfer("\"50.00\"")
                .andExpect(status().isCreated())
                .andExpect(content().json("""
                        {
                          "transferId": "c1a4f7de-2f0b-4a53-8a55-5f1f6f0f7a22",
                          "sourceAccountId": "7b0c3c52-6a54-4a43-9f0e-0d6f0f3a1c11",
                          "targetAccountId": "e52f3a0c-4f55-4c0c-9b8e-3a7d6e1b9c33",
                          "amount": "50.00",
                          "currency": "PEN",
                          "createdAt": "2026-12-31T15:04:05Z"
                        }
                        """, JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "150", "150.5", "true", "\"\"", "\"0\"", "\"-1\"", "\"1.234\"",
            "\"1e3\"", "\"1000000000000\""})
    void rejectsInvalidAmountsEverywhere(String amount) throws Exception {
        String body = "{\"amount\": " + amount + "}";

        expectInvalid(send(ACCOUNT_PATH + "/deposits", body), "amount");
        expectInvalid(send(ACCOUNT_PATH + "/withdrawals", body), "amount");
        expectInvalid(transfer(amount), "amount");
        verifyNoInteractions(money);
    }

    @Test
    void rejectsTransfersWithMissingOrMalformedAccounts() throws Exception {
        expectInvalid(send("/api/v1/transfers", "{\"targetAccountId\": \"" + TARGET + "\", \"amount\": \"1\"}"),
                "sourceAccountId");
        expectInvalid(send("/api/v1/transfers", "{\"sourceAccountId\": \"" + SOURCE + "\", \"amount\": \"1\"}"),
                "targetAccountId");
        expectInvalid(send("/api/v1/transfers",
                "{\"sourceAccountId\": \"abc\", \"targetAccountId\": \"" + TARGET + "\", \"amount\": \"1\"}"),
                "sourceAccountId");
    }

    @ParameterizedTest
    @EnumSource(AccountRule.class)
    void reportsBusinessRules(AccountRule rule) throws Exception {
        given(money.transfer(SOURCE, TARGET, BigDecimal.ONE)).willThrow(new BusinessRuleException(rule));

        expectCode(transfer("\"1\""), 422, rule.name());
    }

    @Test
    void asksToRetryWhenTheAccountIsBusy() throws Exception {
        given(money.withdraw(SOURCE, BigDecimal.ONE)).willThrow(new PessimisticLockingFailureException("busy"));

        expectCode(send(ACCOUNT_PATH + "/withdrawals", "{\"amount\": \"1\"}"), 503, "TEMPORARILY_UNAVAILABLE");
    }

    @Test
    void returnsMovementPagesWithDefaults() throws Exception {
        given(accounts.movements(SOURCE, 0, 20))
                .willReturn(new MovementRepository.Page(List.of(movement()), 0, 20, 21));

        mvc.perform(get(ACCOUNT_PATH + "/movements"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"items": [%s], "page": 0, "size": 20, "totalItems": 21, "totalPages": 2}
                        """.formatted(MOVEMENT_JSON), JsonCompareMode.STRICT));
    }

    @ParameterizedTest
    @CsvSource({"-1,20,page", "1000001,20,page", "x,20,page", "0,0,size", "0,101,size"})
    void rejectsInvalidPagination(String page, String size, String field) throws Exception {
        expectInvalid(mvc.perform(get(ACCOUNT_PATH + "/movements").param("page", page).param("size", size)), field);
        verifyNoInteractions(accounts);
    }

    private ResultActions open(String body) throws Exception {
        return send("/api/v1/accounts", body);
    }

    private ResultActions transfer(String amount) throws Exception {
        return send("/api/v1/transfers", """
                {"sourceAccountId": "%s", "targetAccountId": "%s", "amount": %s}
                """.formatted(SOURCE, TARGET, amount));
    }

    private ResultActions send(String path, String body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static void expectInvalid(ResultActions result, String field) throws Exception {
        expectCode(result, 400, "VALIDATION_ERROR");
        result.andExpect(jsonPath("$.errors[0].field").value(field));
    }

    private static void expectCode(ResultActions result, int status, String code) throws Exception {
        result.andExpect(status().is(status))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(code));
    }

    private static NotFoundException accountNotFound() {
        return new NotFoundException("ACCOUNT_NOT_FOUND", "No existe la cuenta " + SOURCE);
    }

    private static NotFoundException customerNotFound() {
        return new NotFoundException("CUSTOMER_NOT_FOUND", "No existe el cliente " + CUSTOMER);
    }

    private static Account account() {
        return account(Set.of(), null);
    }

    private static Account account(Set<FreezeReason> reasons, Instant closedAt) {
        return Account.restore(new AccountId(SOURCE), AccountNumber.of(1), new AccountHolder(CUSTOMER, "Ana Pérez"),
                Money.zero(Currency.PEN), DailyOutflow.none(Currency.PEN), reasons, closedAt, NOW);
    }

    private static Movement movement() {
        return Movement.restore(1, new AccountId(SOURCE), MovementType.DEPOSIT, pen("150"), pen("150"), null, NOW);
    }

    private static Money pen(String amount) {
        return new Money(new BigDecimal(amount), Currency.PEN);
    }
}
