package com.example.bankaccount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.support.IntegrationTest;
import com.example.bankaccount.support.TestCustomers;
import com.jayway.jsonpath.JsonPath;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
class BankAccountApiIT {

    @Autowired
    MockMvc mvc;

    @Test
    void completesTheDemoFlow() throws Exception {
        String ana = open("Ana", "Pérez", "PEN");
        String luis = open("Luis", "Soto", "PEN");

        send("/api/v1/accounts/" + ana + "/deposits", "{\"amount\": \"150.00\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceAfter").value("150.00"));
        send("/api/v1/accounts/" + ana + "/withdrawals", "{\"amount\": \"30.00\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.balanceAfter").value("120.00"));
        transfer(ana, luis, "50.00").andExpect(status().isCreated());

        expectBalance(ana, "70.00");
        expectBalance(luis, "50.00");
        mvc.perform(get("/api/v1/accounts/{id}/movements", ana).param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].type").value("TRANSFER_OUT"))
                .andExpect(jsonPath("$.items[1].type").value("WITHDRAWAL"))
                .andExpect(jsonPath("$.totalItems").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(get("/api/v1/accounts/{id}/movements", ana).param("size", "2").param("page", "1"))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].type").value("DEPOSIT"));
    }

    @Test
    void rejectedOperationsChangeNothing() throws Exception {
        String pen = open("Ana", "Pérez", "PEN");
        String usd = open("Ana", "Pérez", "USD");
        String otherPen = open("Luis", "Soto", "PEN");

        expectRule(transfer(pen, pen, "1"), "SAME_ACCOUNT_TRANSFER");
        expectRule(transfer(pen, usd, "1"), "CURRENCY_MISMATCH");
        expectRule(transfer(pen, otherPen, "1"), "INSUFFICIENT_FUNDS");
        expectRule(send("/api/v1/accounts/" + pen + "/withdrawals", "{\"amount\": \"1\"}"), "INSUFFICIENT_FUNDS");

        expectBalance(pen, "0.00");
        mvc.perform(get("/api/v1/accounts/{id}/movements", pen))
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void errorsHaveTheDocumentedFields() throws Exception {
        String body = send("/api/v1/accounts", "{}").andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<Map<String, Object>>read(body, "$"))
                .containsOnlyKeys("title", "status", "detail", "code", "errors");
        assertThat(JsonPath.<Map<String, Object>>read(body, "$.errors[0]")).containsOnlyKeys("field", "message");

        String account = open("Ana", "Pérez", "PEN");
        for (ResultActions error : List.of(mvc.perform(get("/api/v1/cards/{id}", UUID.randomUUID())),
                transfer(account, account, "1"))) {
            assertThat(JsonPath.<Map<String, Object>>read(error.andReturn().getResponse().getContentAsString(), "$"))
                    .containsOnlyKeys("title", "status", "detail", "code");
        }
    }

    @Test
    void publishesTheApiDocumentation() throws Exception {
        String docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<Map<String, Object>>read(docs, "$.paths")).containsOnlyKeys(
                "/api/v1/accounts", "/api/v1/accounts/{id}", "/api/v1/accounts/{id}/deposits",
                "/api/v1/accounts/{id}/withdrawals", "/api/v1/accounts/{id}/movements", "/api/v1/transfers",
                "/api/v1/accounts/{id}/cards", "/api/v1/cards/{cardId}", "/api/v1/cards/{cardId}/block",
                "/api/v1/cards/{cardId}/unblock", "/api/v1/cards/{cardId}/cancel", "/api/v1/customers",
                "/api/v1/customers/{id}", "/api/v1/customers/{id}/contact",
                "/api/v1/customers/{id}/accounts");
        for (String request : List.of("CreateCustomerRequest", "ContactRequest")) {
            String phone = JsonPath.read(docs, "$.components.schemas." + request + ".properties.phone.pattern");
            assertThat(List.of("987654321", "+51 987-654-321")).allMatch(value -> value.matches(phone));
            assertThat("887654321").doesNotMatch(phone);
        }
        mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", textBlock = """
            post | /accounts                  | 201 | CUSTOMER_NOT_FOUND | -
            get  | /accounts/{id}             | 200 | ACCOUNT_NOT_FOUND | -
            post | /accounts/{id}/deposits    | 201 | ACCOUNT_NOT_FOUND | -
            post | /accounts/{id}/withdrawals | 201 | ACCOUNT_NOT_FOUND | INSUFFICIENT_FUNDS
            get  | /accounts/{id}/movements   | 200 | ACCOUNT_NOT_FOUND | -
            post | /transfers                 | 201 | ACCOUNT_NOT_FOUND | SAME_ACCOUNT_TRANSFER CURRENCY_MISMATCH INSUFFICIENT_FUNDS
            post | /accounts/{id}/cards       | 201 | ACCOUNT_NOT_FOUND | ACTIVE_CARD_EXISTS
            get  | /accounts/{id}/cards       | 200 | ACCOUNT_NOT_FOUND | -
            get  | /cards/{cardId}            | 200 | CARD_NOT_FOUND    | -
            post | /cards/{cardId}/block      | 200 | CARD_NOT_FOUND    | CARD_CANCELLED
            post | /cards/{cardId}/unblock    | 200 | CARD_NOT_FOUND    | CARD_CANCELLED
            post | /cards/{cardId}/cancel     | 200 | CARD_NOT_FOUND    | -
            post | /customers                 | 201 | -                  | CUSTOMER_ALREADY_EXISTS
            get  | /customers/{id}            | 200 | CUSTOMER_NOT_FOUND | -
            put  | /customers/{id}/contact    | 200 | CUSTOMER_NOT_FOUND | -
            get  | /customers/{id}/accounts   | 200 | CUSTOMER_NOT_FOUND | -
            """)
    void documentsTheResponsesOfEachOperation(String method, String path, String success, String notFound,
            String rules) throws Exception {
        Map<String, String> errors = new HashMap<>();
        errors.put("400", "VALIDATION_ERROR");
        errors.put("404", notFound);
        errors.put("422", rules);
        errors.values().removeIf(Objects::isNull);
        String docs = mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsString();
        Map<String, Object> responses = JsonPath.read(docs,
                "$.paths['/api/v1" + path + "']." + method + ".responses");

        Set<String> statuses = new HashSet<>(errors.keySet());
        statuses.add(success);
        assertThat(responses).containsOnlyKeys(statuses);
        errors.forEach((status, codes) -> {
            Map<String, Object> content = JsonPath.read(responses, "$['" + status + "'].content");
            assertThat(content).containsOnlyKeys("application/problem+json");
            assertThat(JsonPath.<List<String>>read(content, "$..code.enum[*]"))
                    .containsExactlyInAnyOrder(codes.split(" "));
            assertThat(JsonPath.<List<String>>read(content, "$..['$ref']"))
                    .containsExactly("#/components/schemas/Problem");
        });
        assertThat(JsonPath.<Map<String, Object>>read(docs, "$.components.schemas.Problem.properties"))
                .containsOnlyKeys("title", "status", "detail", "code", "errors");
    }

    private String open(String firstNames, String lastNames, String currency) throws Exception {
        String customer = send("/api/v1/customers",
                TestCustomers.json(TestCustomers.nextDni(), firstNames, lastNames))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String account = send("/api/v1/accounts",
                "{\"customerId\": \"%s\", \"currency\": \"%s\"}"
                        .formatted(JsonPath.<String>read(customer, "$.id"), currency))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(account, "$.id");
    }

    private ResultActions transfer(String source, String target, String amount) throws Exception {
        return send("/api/v1/transfers", """
                {"sourceAccountId": "%s", "targetAccountId": "%s", "amount": "%s"}
                """.formatted(source, target, amount));
    }

    private ResultActions send(String path, String body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void expectBalance(String id, String balance) throws Exception {
        mvc.perform(get("/api/v1/accounts/{id}", id)).andExpect(jsonPath("$.balance").value(balance));
    }

    private static void expectRule(ResultActions result, String code) throws Exception {
        result.andExpect(status().is(422)).andExpect(jsonPath("$.code").value(code));
    }
}
