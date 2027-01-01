package com.example.bank;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.bank.support.IntegrationTest;
import com.example.bank.support.TestCustomers;
import com.jayway.jsonpath.JsonPath;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Recorre la API completa por HTTP, con todos los contextos y una base real. */
@IntegrationTest
@ExtendWith(OutputCaptureExtension.class)
class BankApiIT {

    @Autowired
    MockMvc mvc;

    @Test
    void movesMoneyBetweenAccounts() throws Exception {
        String ana = openAccount(register("Ana", "Pérez"), "PEN");
        String luis = openAccount(register("Luis", "Soto"), "PEN");

        assertThat(read(deposit(ana, "150.00", 201), "$.balanceAfter")).isEqualTo("150.00");
        assertThat(read(withdraw(ana, "30.00", 201), "$.balanceAfter")).isEqualTo("120.00");
        transfer(ana, luis, "50.00", 201);

        assertThat(read(account(ana), "$.balance")).isEqualTo("70.00");
        assertThat(read(account(luis), "$.balance")).isEqualTo("50.00");
        String page = call(get("/api/v1/accounts/{id}/movements", ana).param("size", "2"), 200);
        assertThat(JsonPath.<List<String>>read(page, "$.items[*].type")).containsExactly("TRANSFER_OUT", "WITHDRAWAL");
        assertThat(JsonPath.<Integer>read(page, "$.totalItems")).isEqualTo(3);
        assertThat(JsonPath.<Integer>read(page, "$.totalPages")).isEqualTo(2);
        String last = call(get("/api/v1/accounts/{id}/movements", ana).param("size", "2").param("page", "1"), 200);
        assertThat(JsonPath.<List<String>>read(last, "$.items[*].type")).containsExactly("DEPOSIT");
    }

    @Test
    void rejectedOperationsChangeNothing() throws Exception {
        String customer = register("Ana", "Pérez");
        String pen = openAccount(customer, "PEN");
        String usd = openAccount(customer, "USD");
        String rich = openAccount(customer, "PEN");
        deposit(rich, "6000.00", 201);

        assertCode("SAME_ACCOUNT_TRANSFER", transfer(pen, pen, "1", 422));
        assertCode("CURRENCY_MISMATCH", transfer(pen, usd, "1", 422));
        assertCode("INSUFFICIENT_FUNDS", transfer(pen, rich, "1", 422));
        assertCode("INSUFFICIENT_FUNDS", withdraw(pen, "1", 422));
        assertCode("DAILY_LIMIT_EXCEEDED", withdraw(rich, "5000.01", 422));

        assertThat(read(account(pen), "$.balance")).isEqualTo("0.00");
        assertThat(read(account(rich), "$.balance")).isEqualTo("6000.00");
        String movements = call(get("/api/v1/accounts/{id}/movements", pen), 200);
        assertThat(JsonPath.<Integer>read(movements, "$.totalItems")).isZero();
    }

    @Test
    void suspendingAndReactivatingACustomerReachesAccountsAndCards() throws Exception {
        String customer = register("Ana", "Pérez");
        String account = openAccount(customer, "PEN");
        deposit(account, "10.00", 201);
        String card = read(issue(account, 201), "$.id");

        assertThat(read(act("/customers/" + customer + "/suspend"), "$.status")).isEqualTo("SUSPENDED");
        assertThat(read(account(account), "$.status")).isEqualTo("FROZEN");
        assertThat(strings(account(account), "$.freezeReasons")).containsExactly("HOLDER_SUSPENDED");
        assertThat(strings(card(card), "$.blockReasons")).containsExactly("ACCOUNT_FROZEN");
        assertCode("CUSTOMER_SUSPENDED", send(post("/api/v1/accounts"), accountJson(customer, "PEN"), 422));
        assertCode("ACCOUNT_FROZEN", withdraw(account, "1.00", 422));
        deposit(account, "1.00", 201);

        assertThat(read(act("/customers/" + customer + "/reactivate"), "$.status")).isEqualTo("ACTIVE");
        assertThat(read(account(account), "$.status")).isEqualTo("ACTIVE");
        assertThat(read(card(card), "$.status")).isEqualTo("ACTIVE");
        withdraw(account, "11.00", 201);
    }

    @Test
    void freezesUnfreezesAndClosesAnAccount() throws Exception {
        String customer = register("Ana", "Pérez");
        String account = openAccount(customer, "PEN");
        String other = openAccount(customer, "PEN");
        deposit(account, "10.00", 201);
        String card = read(issue(account, 201), "$.id");

        for (int i = 0; i < 2; i++) {
            assertThat(strings(act("/accounts/" + account + "/freeze"), "$.freezeReasons"))
                    .containsExactly("BANK_ORDER");
        }
        assertCode("ACCOUNT_FROZEN", transfer(account, other, "1.00", 422));
        assertCode("ACCOUNT_FROZEN", call(post("/api/v1/accounts/{id}/close", account), 422));
        assertThat(strings(act("/cards/" + card + "/unblock"), "$.blockReasons")).containsExactly("ACCOUNT_FROZEN");

        for (int i = 0; i < 2; i++) {
            assertThat(read(act("/accounts/" + account + "/unfreeze"), "$.status")).isEqualTo("ACTIVE");
        }
        assertCode("ACCOUNT_NOT_EMPTY", call(post("/api/v1/accounts/{id}/close", account), 422));
        withdraw(account, "10.00", 201);
        for (int i = 0; i < 2; i++) {
            assertThat(read(act("/accounts/" + account + "/close"), "$.status")).isEqualTo("CLOSED");
        }

        assertThat(read(card(card), "$.status")).isEqualTo("CANCELLED");
        assertCode("ACCOUNT_CLOSED", deposit(account, "1.00", 422));
        assertCode("ACCOUNT_CLOSED", withdraw(account, "1.00", 422));
        assertCode("ACCOUNT_CLOSED", transfer(account, other, "1.00", 422));
        assertCode("ACCOUNT_CLOSED", transfer(other, account, "1.00", 422));
        assertCode("ACCOUNT_CLOSED", issue(account, 422));
        assertCode("ACCOUNT_CLOSED", call(post("/api/v1/accounts/{id}/freeze", account), 422));
        assertCode("ACCOUNT_CLOSED", call(post("/api/v1/accounts/{id}/unfreeze", account), 422));
        assertThat(read(account(account), "$.balance")).isEqualTo("0.00");
    }

    @Test
    void completesTheCardLifecycle() throws Exception {
        String account = openAccount(register("Ana", "Pérez"), "PEN");
        String issued = issue(account, 201);
        String card = read(issued, "$.id");
        assertThat(read(issued, "$.cardNumber")).matches("999999[0-9]{10}");

        assertCode("ACTIVE_CARD_EXISTS", issue(account, 422));
        for (String[] change : new String[][] {{"block", "BLOCKED"}, {"unblock", "ACTIVE"}, {"cancel", "CANCELLED"}}) {
            for (int i = 0; i < 2; i++) {
                assertThat(read(act("/cards/" + card + "/" + change[0]), "$.status")).isEqualTo(change[1]);
                assertThat(read(card(card), "$.status")).isEqualTo(change[1]);
            }
        }
        assertCode("CARD_CANCELLED", call(post("/api/v1/cards/{id}/block", card), 422));
        assertCode("CARD_CANCELLED", call(post("/api/v1/cards/{id}/unblock", card), 422));

        String replacement = read(issue(account, 201), "$.id");
        String cards = call(get("/api/v1/accounts/{id}/cards", account), 200);
        assertThat(strings(cards, "$.items[*].id")).containsExactly(replacement, card);
        assertThat(strings(cards, "$.items[*].status")).containsExactly("ACTIVE", "CANCELLED");
    }

    /** También con los niveles de log que muestran las peticiones y las respuestas. */
    @Test
    void neverRevealsPersonalDataNorCardNumbers(CapturedOutput output) throws Exception {
        // Lo anterior es de otros tests: si uno falla, MockMvc imprime su petición, con datos de ejemplo.
        int start = output.length();
        String dni = TestCustomers.nextDni();
        List<String> responses = new ArrayList<>();
        String number = withLogging(Map.of("com.example.bank", LogLevel.TRACE,
                "org.springframework.web", LogLevel.DEBUG), () -> {
            String created = send(post("/api/v1/customers"), TestCustomers.json(dni, "Ana", "Pérez"), 201);
            String customer = read(created, "$.id");
            responses.add(created);
            responses.add(send(post("/api/v1/customers"), TestCustomers.json(" " + dni + " ", "Otra", "Persona"),
                    422));
            responses.add(send(put("/api/v1/customers/{id}/contact", customer),
                    "{\"phone\": \"911222333\", \"email\": \"nueva@example.com\", \"firstNames\": \"Otra\"}", 200));
            responses.add(act("/customers/" + customer + "/suspend"));
            responses.add(act("/customers/" + customer + "/reactivate"));
            String account = openAccount(customer, "PEN");
            responses.add(account(account));
            responses.add(call(get("/api/v1/customers/{id}/accounts", customer), 200));
            String issued = issue(account, 201);
            String card = read(issued, "$.id");
            responses.add(issue(account, 422));
            responses.add(card(card));
            responses.add(call(get("/api/v1/accounts/{id}/cards", account), 200));
            responses.add(act("/cards/" + card + "/block"));
            responses.add(act("/cards/" + card + "/unblock"));
            responses.add(act("/cards/" + card + "/cancel"));
            String updated = call(get("/api/v1/customers/{id}", customer), 200);
            assertThat(read(updated, "$.maskedPhone")).isEqualTo("******333");
            assertThat(read(updated, "$.maskedEmail")).isEqualTo("n***@example.com");
            assertThat(read(updated, "$.firstNames")).isEqualTo("Ana");
            assertThat(read(updated, "$.maskedDocumentNumber")).isEqualTo("*****" + dni.substring(5));
            responses.add(updated);
            return read(issued, "$.cardNumber");
        });

        String log = output.toString().substring(start);
        // Lo primero demuestra que la emisión sí llegó al log.
        assertThat(log).contains("IssuedCardResponse[", number.substring(12));
        assertThat(responses + log).doesNotContain(dni, "987654321", "911222333", "cliente@example.com",
                "nueva@example.com", number, number.substring(0, 12));
    }

    /** Ni siquiera con los parámetros de SQL en el log: el número completo nunca llega a la base. */
    @Test
    void neverSendsTheCardNumberToTheDatabase(CapturedOutput output) throws Exception {
        String account = openAccount(register("Ana", "Pérez"), "PEN");

        String number = withLogging(Map.of("org.hibernate.SQL", LogLevel.DEBUG,
                "org.hibernate.orm.jdbc.bind", LogLevel.TRACE), () -> read(issue(account, 201), "$.cardNumber"));

        assertThat(output).contains("insert into cards.card", number.substring(12))
                .doesNotContain(number, number.substring(0, 12));
    }

    @Test
    void errorsHaveTheDocumentedFields() throws Exception {
        String invalid = send(post("/api/v1/accounts"), "{}", 400);
        assertThat(keys(invalid, "$")).containsExactlyInAnyOrder("title", "status", "detail", "code", "errors");
        assertThat(keys(invalid, "$.errors[0]")).containsExactlyInAnyOrder("field", "message");

        String account = openAccount(register("Ana", "Pérez"), "PEN");
        for (String error : List.of(call(get("/api/v1/cards/{id}", UUID.randomUUID()), 404),
                transfer(account, account, "1", 422))) {
            assertThat(keys(error, "$")).containsExactlyInAnyOrder("title", "status", "detail", "code");
        }
    }

    @Test
    void publishesTheApiDocumentation() throws Exception {
        String docs = call(get("/v3/api-docs"), 200);

        for (String request : List.of("CreateCustomerRequest", "ContactRequest")) {
            String phone = JsonPath.read(docs, "$.components.schemas." + request + ".properties.phone.pattern");
            assertThat(List.of("987654321", "+51 987-654-321")).allMatch(value -> value.matches(phone));
            assertThat("887654321").doesNotMatch(phone);
        }
        mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
    }

    // La tabla es la API completa: una operación nueva sin documentar haría fallar documentsNoOtherOperation.
    private static final String OPERATIONS = """
            post | /customers                  | 201 | -                  | CUSTOMER_ALREADY_EXISTS
            get  | /customers/{id}             | 200 | CUSTOMER_NOT_FOUND | -
            put  | /customers/{id}/contact     | 200 | CUSTOMER_NOT_FOUND | -
            post | /customers/{id}/suspend     | 200 | CUSTOMER_NOT_FOUND | -
            post | /customers/{id}/reactivate  | 200 | CUSTOMER_NOT_FOUND | -
            get  | /customers/{id}/accounts    | 200 | CUSTOMER_NOT_FOUND | -
            post | /accounts                   | 201 | CUSTOMER_NOT_FOUND | CUSTOMER_SUSPENDED
            get  | /accounts/{id}              | 200 | ACCOUNT_NOT_FOUND  | -
            post | /accounts/{id}/freeze       | 200 | ACCOUNT_NOT_FOUND  | ACCOUNT_CLOSED
            post | /accounts/{id}/unfreeze     | 200 | ACCOUNT_NOT_FOUND  | ACCOUNT_CLOSED
            post | /accounts/{id}/close        | 200 | ACCOUNT_NOT_FOUND  | ACCOUNT_FROZEN ACCOUNT_NOT_EMPTY
            post | /accounts/{id}/deposits     | 201 | ACCOUNT_NOT_FOUND  | ACCOUNT_CLOSED
            post | /accounts/{id}/withdrawals  | 201 | ACCOUNT_NOT_FOUND  | ACCOUNT_CLOSED ACCOUNT_FROZEN INSUFFICIENT_FUNDS DAILY_LIMIT_EXCEEDED
            get  | /accounts/{id}/movements    | 200 | ACCOUNT_NOT_FOUND  | -
            post | /transfers                  | 201 | ACCOUNT_NOT_FOUND  | SAME_ACCOUNT_TRANSFER ACCOUNT_CLOSED ACCOUNT_FROZEN CURRENCY_MISMATCH INSUFFICIENT_FUNDS DAILY_LIMIT_EXCEEDED
            post | /accounts/{id}/cards        | 201 | ACCOUNT_NOT_FOUND  | ACCOUNT_FROZEN ACCOUNT_CLOSED ACTIVE_CARD_EXISTS
            get  | /accounts/{id}/cards        | 200 | ACCOUNT_NOT_FOUND  | -
            get  | /cards/{cardId}             | 200 | CARD_NOT_FOUND     | -
            post | /cards/{cardId}/block       | 200 | CARD_NOT_FOUND     | CARD_CANCELLED
            post | /cards/{cardId}/unblock     | 200 | CARD_NOT_FOUND     | CARD_CANCELLED
            post | /cards/{cardId}/cancel      | 200 | CARD_NOT_FOUND     | -
            """;

    @Test
    void documentsNoOtherOperation() throws Exception {
        Map<String, Map<String, Object>> paths = JsonPath.read(call(get("/v3/api-docs"), 200), "$.paths");
        List<String> documented = new ArrayList<>();
        paths.forEach((path, operations) -> operations.keySet().forEach(method -> documented.add(method + " " + path)));

        assertThat(documented).containsExactlyInAnyOrderElementsOf(OPERATIONS.lines()
                .map(line -> line.split("\\s*\\|\\s*")).map(row -> row[0] + " /api/v1" + row[1]).toList());
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', nullValues = "-", textBlock = OPERATIONS)
    void documentsTheResponsesOfEachOperation(String method, String path, String success, String notFound,
            String rules) throws Exception {
        Map<String, String> errors = new HashMap<>();
        errors.put("400", "VALIDATION_ERROR");
        errors.put("404", notFound);
        errors.put("422", rules);
        errors.put("503", "TEMPORARILY_UNAVAILABLE");
        errors.values().removeIf(Objects::isNull);
        String docs = call(get("/v3/api-docs"), 200);
        Map<String, Object> responses = JsonPath.read(docs, "$.paths['/api/v1" + path + "']." + method + ".responses");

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
        assertThat(keys(docs, "$.components.schemas.Problem.properties"))
                .containsExactlyInAnyOrder("title", "status", "detail", "code", "errors");
    }

    private String register(String firstNames, String lastNames) throws Exception {
        return read(send(post("/api/v1/customers"),
                TestCustomers.json(TestCustomers.nextDni(), firstNames, lastNames), 201), "$.id");
    }

    private String openAccount(String customer, String currency) throws Exception {
        return read(send(post("/api/v1/accounts"), accountJson(customer, currency), 201), "$.id");
    }

    private static String accountJson(String customer, String currency) {
        return "{\"customerId\": \"%s\", \"currency\": \"%s\"}".formatted(customer, currency);
    }

    private String account(String id) throws Exception {
        return call(get("/api/v1/accounts/{id}", id), 200);
    }

    private String card(String id) throws Exception {
        return call(get("/api/v1/cards/{id}", id), 200);
    }

    private String deposit(String account, String amount, int status) throws Exception {
        return send(post("/api/v1/accounts/{id}/deposits", account), "{\"amount\": \"" + amount + "\"}", status);
    }

    private String withdraw(String account, String amount, int status) throws Exception {
        return send(post("/api/v1/accounts/{id}/withdrawals", account), "{\"amount\": \"" + amount + "\"}", status);
    }

    private String transfer(String source, String target, String amount, int status) throws Exception {
        return send(post("/api/v1/transfers"), """
                {"sourceAccountId": "%s", "targetAccountId": "%s", "amount": "%s"}
                """.formatted(source, target, amount), status);
    }

    private String issue(String account, int status) throws Exception {
        return call(post("/api/v1/accounts/{id}/cards", account), status);
    }

    /** Acción de estado aceptada. */
    private String act(String path) throws Exception {
        return call(post("/api/v1" + path), 200);
    }

    private String send(MockHttpServletRequestBuilder request, String body, int status) throws Exception {
        return call(request.contentType(MediaType.APPLICATION_JSON).content(body), status);
    }

    private String call(MockHttpServletRequestBuilder request, int status) throws Exception {
        return mvc.perform(request).andExpect(status().is(status)).andReturn().getResponse().getContentAsString();
    }

    private static String read(String json, String path) {
        return JsonPath.read(json, path);
    }

    private static List<String> strings(String json, String path) {
        return JsonPath.read(json, path);
    }

    private static Set<String> keys(String json, String path) {
        return JsonPath.<Map<String, Object>>read(json, path).keySet();
    }

    private static void assertCode(String code, String response) {
        assertThat(read(response, "$.code")).isEqualTo(code);
    }

    private interface Journey {
        String run() throws Exception;
    }

    private static String withLogging(Map<String, LogLevel> levels, Journey journey) throws Exception {
        LoggingSystem logging = LoggingSystem.get(BankApiIT.class.getClassLoader());
        levels.forEach(logging::setLogLevel);
        try {
            return journey.run();
        } finally {
            levels.keySet().forEach(logger -> logging.setLogLevel(logger, null));
        }
    }
}
