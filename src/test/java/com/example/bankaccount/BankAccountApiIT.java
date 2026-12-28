package com.example.bankaccount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.support.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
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
        String ana = open("Ana Pérez", "PEN");
        String luis = open("Luis Soto", "PEN");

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
        String pen = open("Ana Pérez", "PEN");
        String usd = open("Ana Pérez", "USD");
        String otherPen = open("Luis Soto", "PEN");

        expectRule(transfer(pen, pen, "1"), "SAME_ACCOUNT_TRANSFER");
        expectRule(transfer(pen, usd, "1"), "CURRENCY_MISMATCH");
        expectRule(transfer(pen, otherPen, "1"), "INSUFFICIENT_FUNDS");
        expectRule(send("/api/v1/accounts/" + pen + "/withdrawals", "{\"amount\": \"1\"}"), "INSUFFICIENT_FUNDS");

        expectBalance(pen, "0.00");
        mvc.perform(get("/api/v1/accounts/{id}/movements", pen))
                .andExpect(jsonPath("$.totalItems").value(0));
    }

    @Test
    void publishesTheApiDocumentation() throws Exception {
        String docs = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        assertThat(JsonPath.<Map<String, Object>>read(docs, "$.paths")).containsOnlyKeys(
                "/api/v1/accounts", "/api/v1/accounts/{id}", "/api/v1/accounts/{id}/deposits",
                "/api/v1/accounts/{id}/withdrawals", "/api/v1/accounts/{id}/movements", "/api/v1/transfers",
                "/api/v1/accounts/{id}/cards", "/api/v1/cards/{cardId}", "/api/v1/cards/{cardId}/block",
                "/api/v1/cards/{cardId}/unblock", "/api/v1/cards/{cardId}/cancel");
        for (String path : List.of("/api/v1/accounts", "/api/v1/accounts/{id}/deposits",
                "/api/v1/accounts/{id}/withdrawals", "/api/v1/transfers", "/api/v1/accounts/{id}/cards")) {
            assertThat(JsonPath.<Map<String, Object>>read(docs, "$.paths['" + path + "'].post.responses"))
                    .as(path).containsOnlyKeys("201");
        }
        mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
    }

    private String open(String holderName, String currency) throws Exception {
        String account = send("/api/v1/accounts",
                "{\"holderName\": \"%s\", \"currency\": \"%s\"}".formatted(holderName, currency))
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
