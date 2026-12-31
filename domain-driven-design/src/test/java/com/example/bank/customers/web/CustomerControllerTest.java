package com.example.bank.customers.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bank.customers.application.CustomerService;
import com.example.bank.customers.domain.ContactDetails;
import com.example.bank.customers.domain.Customer;
import com.example.bank.customers.domain.CustomerId;
import com.example.bank.customers.domain.CustomerRule;
import com.example.bank.customers.domain.CustomerStatus;
import com.example.bank.customers.domain.DocumentType;
import com.example.bank.customers.domain.EmailAddress;
import com.example.bank.customers.domain.FullName;
import com.example.bank.customers.domain.IdentityDocument;
import com.example.bank.customers.domain.PhoneNumber;
import com.example.bank.shared.BusinessRuleException;
import com.example.bank.shared.NotFoundException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.json.JsonMapper;

@WebMvcTest(CustomerController.class)
@ExtendWith(OutputCaptureExtension.class)
class CustomerControllerTest {

    private static final JsonMapper JSON = new JsonMapper();

    private static final UUID ID = UUID.fromString("3d2f7c1e-8b0a-4f55-9a53-1c7e2b9d4f60");

    private static final String CUSTOMER_JSON = """
            {
              "id": "3d2f7c1e-8b0a-4f55-9a53-1c7e2b9d4f60",
              "documentType": "DNI",
              "maskedDocumentNumber": "*****678",
              "firstNames": "Ana",
              "lastNames": "Pérez",
              "maskedPhone": "******321",
              "maskedEmail": "a***@example.com",
              "status": "ACTIVE",
              "createdAt": "2026-12-30T15:04:05Z"
            }
            """;

    private static final Map<String, Object> VALID = Map.of("documentType", "DNI", "documentNumber", "12345678",
            "firstNames", "Ana", "lastNames", "Pérez", "phone", "987654321", "email", "ana@example.com");

    @Autowired
    MockMvc mvc;

    @MockitoBean
    CustomerService service;

    @Test
    void createsCustomersWithNormalizedData() throws Exception {
        given(service.register(new IdentityDocument(DocumentType.PASSPORT, "AB1234"), new FullName("Ana", "Pérez"),
                contact("+51987654321", "Ana@example.com"))).willReturn(customer());

        create(with(Map.of("documentType", "PASSPORT", "documentNumber", " ab1234 ", "firstNames", "\u00a0Ana ",
                "lastNames", " Pérez\u00a0", "phone", "+51 987-654-321", "email", " Ana@example.com\u00a0")))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/v1/customers/" + ID))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json(CUSTOMER_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void acceptsTheLongestNamesAndEmail() throws Exception {
        given(service.register(any(), any(), any())).willReturn(customer());

        create(with(Map.of("firstNames", "a".repeat(50), "lastNames", "b".repeat(60), "email", email(254))))
                .andExpect(status().isCreated());
    }

    @ParameterizedTest
    @ValueSource(strings = {"documentType", "documentNumber", "firstNames", "lastNames", "phone", "email"})
    void requiresEveryField(String field) throws Exception {
        Map<String, Object> missing = new HashMap<>(VALID);
        missing.remove(field);

        expectInvalid(create(missing), field);
        expectInvalid(create(with(Map.of(field, "  "))), field);
    }

    static Stream<Arguments> invalidValues() {
        return Stream.of(
                arguments("documentType", "RUC"),
                arguments("documentType", "dni"),
                arguments("documentNumber", "1234567"),
                arguments("firstNames", "a".repeat(51)),
                arguments("firstNames", "Ana\u0000X"),
                arguments("firstNames", "Ana\nX"),
                arguments("firstNames", "\u00a0"),
                arguments("firstNames", "\u200b"),
                arguments("lastNames", "b".repeat(61)),
                arguments("lastNames", "\u200b"),
                arguments("phone", "887654321"),
                arguments("phone", "+1 987654321"),
                arguments("email", "ana"),
                arguments("email", "a\u0001b"),
                arguments("email", email(255)));
    }

    @ParameterizedTest
    @MethodSource("invalidValues")
    void rejectsInvalidValues(String field, String value) throws Exception {
        expectInvalid(create(with(Map.of(field, value))), field);
        verify(service, never()).register(any(), any(), any());
    }

    // Un sustituto suelto no se puede guardar en PostgreSQL.
    @ParameterizedTest
    @ValueSource(strings = {"firstNames", "lastNames", "email"})
    void rejectsLoneSurrogates(String field) throws Exception {
        String valid = (String) VALID.get(field);
        String body = JSON.writeValueAsString(VALID).replace(valid, "\\ud800" + valid);

        expectInvalid(create(body), field);
    }

    @ParameterizedTest
    @ValueSource(strings = {"documentNumber", "firstNames", "lastNames", "phone"})
    void rejectsNumbersInsteadOfText(String field) throws Exception {
        expectInvalid(create(with(Map.of(field, 987654321))), field);
    }

    @Test
    void doesNotCheckTheNumberOfAnUnknownDocumentType() throws Exception {
        expectInvalid(create(with(Map.of("documentType", "RUC", "documentNumber", "1"))), "documentType");
    }

    @Test
    void rejectsRepeatedDocumentsWithoutRevealingThem() throws Exception {
        given(service.register(any(), any(), any())).willThrow(new BusinessRuleException(CustomerRule.CUSTOMER_ALREADY_EXISTS));

        create(VALID).andExpect(status().is(422))
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("CUSTOMER_ALREADY_EXISTS"))
                .andExpect(content().string(not(containsString("12345678"))));
    }

    @Test
    void returnsCustomers() throws Exception {
        given(service.get(ID)).willReturn(customer());

        mvc.perform(get("/api/v1/customers/{id}", ID))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json(CUSTOMER_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void changesOnlyTheContact() throws Exception {
        given(service.changeContact(ID, contact("+51987654321", "ana@example.com"))).willReturn(customer());

        changeContact(VALID)
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json(CUSTOMER_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void requiresAValidPhoneAndEmailToChangeTheContact() throws Exception {
        expectInvalid(changeContact(Map.of("email", "ana@example.com")), "phone");
        expectInvalid(changeContact(Map.of("phone", "987654321")), "email");
        expectInvalid(changeContact(Map.of("phone", "123", "email", "ana@example.com")), "phone");
        expectInvalid(changeContact(Map.of("phone", "987654321", "email", "ana")), "email");
        verify(service, never()).changeContact(any(), any());
    }

    @Test
    void suspendsAndReactivates() throws Exception {
        given(service.suspend(ID)).willReturn(customer(CustomerStatus.SUSPENDED));
        given(service.reactivate(ID)).willReturn(customer());

        mvc.perform(post("/api/v1/customers/{id}/suspend", ID))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.status").value("SUSPENDED"));
        mvc.perform(post("/api/v1/customers/{id}/reactivate", ID))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().json(CUSTOMER_JSON, JsonCompareMode.STRICT));
    }

    @Test
    void rejectsUnknownAndMalformedIds() throws Exception {
        NotFoundException notFound = new NotFoundException("CUSTOMER_NOT_FOUND", "No existe el cliente " + ID);
        given(service.get(ID)).willThrow(notFound);
        given(service.changeContact(any(), any())).willThrow(notFound);
        given(service.suspend(ID)).willThrow(notFound);
        given(service.reactivate(ID)).willThrow(notFound);

        for (ResultActions result : List.of(mvc.perform(get("/api/v1/customers/{id}", ID)), changeContact(VALID),
                mvc.perform(post("/api/v1/customers/{id}/suspend", ID)),
                mvc.perform(post("/api/v1/customers/{id}/reactivate", ID)))) {
            result.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CUSTOMER_NOT_FOUND"));
        }
        for (ResultActions result : List.of(mvc.perform(get("/api/v1/customers/abc")),
                mvc.perform(post("/api/v1/customers/abc/suspend")),
                mvc.perform(post("/api/v1/customers/abc/reactivate")))) {
            result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
    }

    @Test
    void reportsMalformedJsonWithoutNamingAField() throws Exception {
        mvc.perform(put("/api/v1/customers/{id}/contact", ID).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phone\": 98x, \"email\": \"ana@example.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors").doesNotExist());
    }

    // En DEBUG, Spring registra las excepciones resueltas con los valores rechazados.
    @Test
    void debugLogsDoNotRevealRejectedValues(CapturedOutput output) throws Exception {
        LoggingSystem logging = LoggingSystem.get(getClass().getClassLoader());
        logging.setLogLevel("org.springframework.web", LogLevel.DEBUG);
        try {
            create(with(Map.of("documentNumber", "SECRETO9", "phone", "555123456", "email", "correo-privado")))
                    .andExpect(status().isBadRequest());
            create(with(Map.of("phone", 555123456))).andExpect(status().isBadRequest());
            changeContact(Map.of("phone", "555123456", "email", "correo-privado"))
                    .andExpect(status().isBadRequest());
        } finally {
            logging.setLogLevel("org.springframework.web", null);
        }

        assertThat(output).contains("DEBUG").doesNotContain("SECRETO9", "555123456", "correo-privado");
    }

    @Test
    void requestsNeverPrintPersonalData() {
        assertThat(new CreateCustomerRequest("DNI", "12345678", "Ana", "Pérez", "987654321", "ana@example.com")
                + " " + new ContactRequest("987654321", "ana@example.com"))
                .doesNotContain("12345678", "987654321", "ana@example.com");
    }

    private static Map<String, Object> with(Map<String, Object> changes) {
        Map<String, Object> body = new HashMap<>(VALID);
        body.putAll(changes);
        return body;
    }

    /** Correo válido de la longitud pedida: 64 caracteres locales y etiquetas de dominio de 63 como máximo. */
    private static String email(int length) {
        String domain = "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(length - 64 - 1 - 128 - 4) + ".com";
        return "a".repeat(64) + "@" + domain;
    }

    private ResultActions create(Map<String, Object> body) throws Exception {
        return create(JSON.writeValueAsString(body));
    }

    private ResultActions create(String body) throws Exception {
        return mvc.perform(post("/api/v1/customers").contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions changeContact(Map<String, Object> body) throws Exception {
        return mvc.perform(put("/api/v1/customers/{id}/contact", ID)
                .contentType(MediaType.APPLICATION_JSON).content(JSON.writeValueAsString(body)));
    }

    private static void expectInvalid(ResultActions result, String field) throws Exception {
        result.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value(field));
    }

    private static ContactDetails contact(String phone, String email) {
        return new ContactDetails(new PhoneNumber(phone), new EmailAddress(email));
    }

    private static Customer customer() {
        return customer(CustomerStatus.ACTIVE);
    }

    private static Customer customer(CustomerStatus status) {
        return Customer.restore(new CustomerId(ID), new IdentityDocument(DocumentType.DNI, "12345678"),
                new FullName("Ana", "Pérez"), contact("+51987654321", "ana@example.com"), status,
                Instant.parse("2026-12-30T15:04:05Z"));
    }
}
