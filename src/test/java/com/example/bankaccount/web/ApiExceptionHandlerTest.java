package com.example.bankaccount.web;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bankaccount.domain.AccountNotFoundException;
import com.example.bankaccount.domain.BusinessRuleException;
import com.example.bankaccount.domain.BusinessRuleException.Rule;
import com.example.bankaccount.domain.CardNotFoundException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(ApiExceptionHandlerTest.FailingController.class)
@Import(ApiExceptionHandlerTest.FailingController.class)
class ApiExceptionHandlerTest {

    @Autowired
    MockMvc mvc;

    @RestController
    static class FailingController {

        record Body(@NotNull(message = "Es obligatorio") String name, UUID reference, Integer count) {
        }

        @GetMapping("/failing/not-found/{id}")
        void notFound(@PathVariable UUID id) {
            throw new AccountNotFoundException(id);
        }

        @GetMapping("/failing/card-not-found/{id}")
        void cardNotFound(@PathVariable UUID id) {
            throw new CardNotFoundException(id);
        }

        @GetMapping("/failing/rule/{rule}")
        void rule(@PathVariable Rule rule) {
            throw new BusinessRuleException(rule);
        }

        @GetMapping("/failing/unexpected")
        void unexpected() {
            throw new IllegalStateException("secret");
        }

        @GetMapping("/failing/param")
        void param(@RequestParam @Min(value = 1, message = "Debe ser 1 o más") int size) {
        }

        @PostMapping("/failing/body")
        void body(@Valid @RequestBody Body body) {
        }
    }

    @Test
    void mapsUnknownAccountsTo404() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(get("/failing/not-found/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value(containsString(id.toString())));
    }

    @Test
    void mapsUnknownCardsTo404() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(get("/failing/card-not-found/{id}", id))
                .andExpect(status().isNotFound())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.code").value("CARD_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("No existe la tarjeta " + id));
    }

    @ParameterizedTest
    @CsvSource({
            "ACTIVE_CARD_EXISTS, La cuenta ya tiene una tarjeta vigente",
            "CARD_CANCELLED, La tarjeta está cancelada"
    })
    void mapsCardRulesToTheirCodeAndMessage(String code, String message) throws Exception {
        mvc.perform(get("/failing/rule/{rule}", code))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.detail").value(message));
    }

    @ParameterizedTest
    @EnumSource(Rule.class)
    void mapsBusinessRulesTo422(Rule rule) throws Exception {
        mvc.perform(get("/failing/rule/{rule}", rule))
                .andExpect(status().is(422))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value(rule.name()));
    }

    @Test
    void hidesTheDetailsOfUnexpectedErrors() throws Exception {
        mvc.perform(get("/failing/unexpected"))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(content().string(not(containsString("secret"))));
    }

    @Test
    void reportsInvalidBodyFields() throws Exception {
        mvc.perform(post("/failing/body").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].message").value("Es obligatorio"));
    }

    // Jackson también da la ruta del campo cuando el JSON se corta dentro de un valor.
    @ParameterizedTest
    @ValueSource(strings = {"{", "{\"name\": ", "{\"name\": \"An", "{\"name\": \"A\\q\"}", "[]"})
    void reportsMalformedJson(String body) throws Exception {
        mvc.perform(post("/failing/body").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    // Jackson se detiene en el tipo incorrecto, antes de llegar a la parte mal formada.
    @ParameterizedTest
    @ValueSource(strings = {"{\"reference\": 98x}", "{\"reference\": 98", "{\"reference\": \"abc\"x}",
            "{\"reference\": \"abc\", \"name\": }", "{\"reference\": true, \"name\"", "{\"count\": \"abc\"x}",
            "{\"count\": 99999999999x}", "{\"name\": {\"a\": 1x}}",
            "{\"reference\": 98} 5", "{\"reference\": 98}{\"b\": 1}", "{\"reference\": {\"a\": 1}} []",
            "{\"count\": \"abc\"} null", "5 6"})
    void reportsMalformedJsonAfterAWrongType(String body) throws Exception {
        reportsMalformedJson(body);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            reference | {"reference": 98, "name": "Ana"}
            reference | {"reference": "abc", "name": "Ana"}
            reference | {"reference": {"a": [1]}, "name": "Ana"}
            count     | {"count": "abc", "name": "Ana"}
            """)
    void namesTheFieldWithAWrongType(String field, String body) throws Exception {
        mvc.perform(post("/failing/body").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value(field))
                .andExpect(jsonPath("$.errors[0].message").value("Formato no válido"));
    }

    @Test
    void reportsInvalidParameters() throws Exception {
        mvc.perform(get("/failing/param").param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("size"))
                .andExpect(jsonPath("$.errors[0].message").value("Debe ser 1 o más"));
        mvc.perform(get("/failing/not-found/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("id"));
    }

    @Test
    void keepsStandardHttpErrorsWithoutCode() throws Exception {
        mvc.perform(get("/unknown"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").doesNotExist());
        mvc.perform(delete("/failing/unexpected"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.code").doesNotExist());
        mvc.perform(post("/failing/body").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").doesNotExist());
    }
}
