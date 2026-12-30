package com.example.bankaccount;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.support.IntegrationTest;
import com.example.bankaccount.support.TestCustomers;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class CustomerApiIT {

    @Autowired
    MockMvc mvc;

    @Test
    void completesTheCustomerFlowWithoutRevealingPersonalData(CapturedOutput output) throws Exception {
        String dni = TestCustomers.nextDni();
        StringBuilder responses = new StringBuilder();

        String created = send(post("/api/v1/customers"), TestCustomers.json(dni, "Ana", "Pérez"), 201, responses);
        String customer = JsonPath.read(created, "$.id");
        String repeated = send(post("/api/v1/customers"), TestCustomers.json(" " + dni + " ", "Otra", "Persona"),
                422, responses);
        assertThat(JsonPath.<String>read(repeated, "$.code")).isEqualTo("CUSTOMER_ALREADY_EXISTS");
        assertThat(repeated).doesNotContain(customer);

        String first = openAccount(customer, responses);
        String second = openAccount(customer, responses);
        String accounts = send(get("/api/v1/customers/{id}/accounts", customer), "", 200, responses);
        assertThat(JsonPath.<List<String>>read(accounts, "$.items[*].id")).containsExactly(second, first);
        assertThat(JsonPath.<List<String>>read(accounts, "$.items[*].holderName"))
                .containsExactly("Ana Pérez", "Ana Pérez");
        assertThat(accounts).doesNotContain(customer);

        send(put("/api/v1/customers/{id}/contact", customer),
                "{\"phone\": \"911222333\", \"email\": \"nueva@example.com\", \"firstNames\": \"Otra\"}",
                200, responses);
        String updated = send(get("/api/v1/customers/{id}", customer), "", 200, responses);
        assertThat(JsonPath.<String>read(updated, "$.maskedPhone")).isEqualTo("******333");
        assertThat(JsonPath.<String>read(updated, "$.maskedEmail")).isEqualTo("n***@example.com");
        assertThat(JsonPath.<String>read(updated, "$.firstNames")).isEqualTo("Ana");
        assertThat(JsonPath.<String>read(updated, "$.maskedDocumentNumber")).isEqualTo("*****" + dni.substring(5));

        assertThat(responses.toString() + output).doesNotContain(dni, "987654321", "911222333",
                "cliente@example.com", "nueva@example.com");
    }

    private String openAccount(String customer, StringBuilder responses) throws Exception {
        String account = send(post("/api/v1/accounts"),
                "{\"customerId\": \"%s\", \"currency\": \"PEN\"}".formatted(customer), 201, responses);
        return JsonPath.read(account, "$.id");
    }

    private String send(MockHttpServletRequestBuilder request, String body, int status, StringBuilder responses)
            throws Exception {
        String response = mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().is(status)).andReturn().getResponse().getContentAsString();
        responses.append(response);
        return response;
    }
}
