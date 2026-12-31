package com.example.bankaccount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.support.IntegrationTest;
import com.example.bankaccount.support.TestCustomers;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class CardApiIT {

    @Autowired
    MockMvc mvc;

    @Test
    void completesTheCardLifecycle() throws Exception {
        String account = openAccount();

        String issued = body(issue(account).andExpect(status().isCreated()));
        String card = JsonPath.read(issued, "$.id");
        String number = JsonPath.read(issued, "$.cardNumber");
        assertThat(number).matches("999999[0-9]{10}");

        expectRule(issue(account), "ACTIVE_CARD_EXISTS");
        expectChange(card, "block", "BLOCKED");
        expectChange(card, "block", "BLOCKED");
        expectRule(issue(account), "ACTIVE_CARD_EXISTS");
        expectChange(card, "unblock", "ACTIVE");
        expectChange(card, "unblock", "ACTIVE");
        expectChange(card, "cancel", "CANCELLED");
        expectChange(card, "cancel", "CANCELLED");
        expectRule(change(card, "block"), "CARD_CANCELLED");
        expectRule(change(card, "unblock"), "CARD_CANCELLED");

        String replacement = JsonPath.read(body(issue(account).andExpect(status().isCreated())), "$.id");
        mvc.perform(get("/api/v1/accounts/{id}/cards", account))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].id").value(replacement))
                .andExpect(jsonPath("$.items[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$.items[1].id").value(card))
                .andExpect(jsonPath("$.items[1].status").value("CANCELLED"));
    }

    @Test
    void showsTheFullNumberOnlyWhenIssuing() throws Exception {
        String account = openAccount();
        String issued = body(issue(account).andExpect(status().isCreated()));
        String card = JsonPath.read(issued, "$.id");
        String number = JsonPath.read(issued, "$.cardNumber");

        String laterResponses = body(mvc.perform(get("/api/v1/cards/{id}", card)).andExpect(status().isOk()))
                + body(mvc.perform(get("/api/v1/accounts/{id}/cards", account)).andExpect(status().isOk()))
                + body(change(card, "block").andExpect(status().isOk()))
                + body(change(card, "unblock").andExpect(status().isOk()))
                + body(change(card, "cancel").andExpect(status().isOk()));

        assertThat(laterResponses)
                .contains("**** **** **** " + number.substring(12))
                .doesNotContain(number, "cardNumber");
    }

    /** También con los niveles de log que muestran las respuestas y los parámetros de SQL. */
    @Test
    void neverLogsTheFullNumber(CapturedOutput output) throws Exception {
        String account = openAccount();
        LoggingSystem logging = LoggingSystem.get(getClass().getClassLoader());
        Map<String, LogLevel> levels = Map.of("com.example.bankaccount", LogLevel.TRACE,
                "org.springframework.web", LogLevel.DEBUG, "org.hibernate.SQL", LogLevel.DEBUG,
                "org.hibernate.orm.jdbc.bind", LogLevel.TRACE);
        levels.forEach(logging::setLogLevel);
        String number;
        try {
            String issued = body(issue(account).andExpect(status().isCreated()));
            number = JsonPath.read(issued, "$.cardNumber");
            String card = JsonPath.read(issued, "$.id");
            expectRule(issue(account), "ACTIVE_CARD_EXISTS");
            expectChange(card, "cancel", "CANCELLED");
            expectRule(change(card, "block"), "CARD_CANCELLED");
        } finally {
            levels.keySet().forEach(logger -> logging.setLogLevel(logger, null));
        }

        // Lo primero demuestra que la emisión sí llegó al log.
        assertThat(output).contains("IssuedCardResponse[", "insert into card", number.substring(12))
                .doesNotContain(number, number.substring(0, 12));
    }

    @Test
    void rejectsUnknownAndMalformedIds() throws Exception {
        for (String card : List.of("/api/v1/cards/{id}", "/api/v1/cards/{id}/block", "/api/v1/cards/{id}/unblock",
                "/api/v1/cards/{id}/cancel")) {
            expectIdErrors(card.endsWith("}") ? HttpMethod.GET : HttpMethod.POST, card, "CARD_NOT_FOUND", "cardId");
        }
        expectIdErrors(HttpMethod.GET, "/api/v1/accounts/{id}/cards", "ACCOUNT_NOT_FOUND", "id");
        expectIdErrors(HttpMethod.POST, "/api/v1/accounts/{id}/cards", "ACCOUNT_NOT_FOUND", "id");
    }

    private void expectIdErrors(HttpMethod method, String path, String notFound, String parameter) throws Exception {
        mvc.perform(request(method, path, UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(notFound));
        mvc.perform(request(method, path, "abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value(parameter));
    }

    private String openAccount() throws Exception {
        String customer = body(mvc.perform(post("/api/v1/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestCustomers.json(TestCustomers.nextDni(), "Ana", "Pérez")))
                .andExpect(status().isCreated()));
        String account = body(mvc.perform(post("/api/v1/accounts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\": \"%s\", \"currency\": \"PEN\"}"
                                .formatted(JsonPath.<String>read(customer, "$.id"))))
                .andExpect(status().isCreated()));
        return JsonPath.read(account, "$.id");
    }

    private ResultActions issue(String account) throws Exception {
        return mvc.perform(post("/api/v1/accounts/{id}/cards", account));
    }

    private ResultActions change(String card, String action) throws Exception {
        return mvc.perform(post("/api/v1/cards/{id}/{action}", card, action));
    }

    // Vuelve a leer la tarjeta: la respuesta del cambio no demuestra que se haya guardado.
    private void expectChange(String card, String action, String expected) throws Exception {
        change(card, action).andExpect(status().isOk()).andExpect(jsonPath("$.status").value(expected));
        mvc.perform(get("/api/v1/cards/{id}", card))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value(expected));
    }

    private static void expectRule(ResultActions result, String code) throws Exception {
        result.andExpect(status().is(422))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(code));
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }
}
