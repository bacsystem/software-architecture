package com.example.bankaccount.postman;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;

/** El generador crea una petición correcta o falla diciendo qué falta; nunca crea una rota sin avisar. */
class PostmanCollectionTest {

    private static final String NO_CONTENT = "\"responses\": {\"204\": {}}";

    @TempDir
    Path scripts;

    @BeforeEach
    void collectionScript() throws IOException {
        write("collection.pre-request.js", """
                const prerequisites = {
                    accountId: account,
                    // Comentario.
                    phoneNumberId: () => ensure('phoneNumberId', '/phone-numbers', async () => create('/x', {
                        notAPrerequisite: 1
                    }))
                };
                """);
    }

    @ParameterizedTest
    @CsvSource({
            "/api/v1/accounts/{id}, {{baseUrl}}/api/v1/accounts/{{accountId}}",
            "/api/v1/phone-numbers/{id}, {{baseUrl}}/api/v1/phone-numbers/{{phoneNumberId}}",
            "/api/v1/phones/{phone-number-id}, {{baseUrl}}/api/v1/phones/{{phoneNumberId}}"})
    void namesPathVariablesAfterTheirResource(String path, String url) {
        assertThat(request(path, NO_CONTENT).at("/url/raw").asString()).isEqualTo(url);
    }

    @Test
    void savesTheIdOfAHyphenatedResource() {
        JsonNode item = item("/api/v1/phone-numbers", """
                "responses": {"201": {"content": {"application/json": {"schema":
                    {"properties": {"id": {"type": "string", "format": "uuid"}}}}}}}""");

        assertThat(item.at("/event/1/script/exec").toString())
                .contains("pm.collectionVariables.set('phoneNumberId', pm.response.json().id)");
    }

    @ParameterizedTest
    @CsvSource({
            "/{id}, /{id}",
            "/reports/{id}.pdf, {id}.pdf"})
    void rejectsPathsItCannotFill(String path, String reason) {
        assertFails(path, NO_CONTENT, reason);
    }

    @Test
    void rejectsVariablesThatNothingCreates() {
        assertFails("/api/v1/branches/{id}", NO_CONTENT, "branchId", "prerequisites");
        assertFails("/api/v1/things/{notAPrerequisite}", NO_CONTENT, "notAPrerequisite");
        assertFails("/api/v1/accounts", body("""
                {"properties": {"branchId": {"type": "string", "format": "uuid"}}}"""), "branchId");
    }

    @Test
    void acceptsVariablesSetByTheOwnScript() throws IOException {
        write("post-branches-id.pre-request.js", "pm.variables.set('branchId', '1');\n");

        assertThat(request("/api/v1/branches/{id}", NO_CONTENT).at("/url/raw").asString())
                .endsWith("/branches/{{branchId}}");
    }

    @Test
    void sendsRequiredHeaders() {
        JsonNode header = request("/api/v1/accounts", parameters("""
                {"name": "X-Channel", "in": "header", "required": true, "example": "WEB"},
                {"name": "X-Optional", "in": "header", "schema": {"type": "string"}}""")).get("header");

        assertThat(header).hasSize(1);
        assertThat(header.at("/0/key").asString()).isEqualTo("X-Channel");
        assertThat(header.at("/0/value").asString()).isEqualTo("WEB");
    }

    @Test
    void takesHeadersFromTheOwnScript() throws IOException {
        String operation = parameters("""
                {"name": "Idempotency-Key", "in": "header", "required": true,
                 "schema": {"type": "string", "format": "uuid"}}""");
        assertFails("/api/v1/accounts", operation, "idempotencyKey");

        write("post-accounts.pre-request.js", "pm.variables.set('idempotencyKey', pm.variables.replaceIn('{{$guid}}'));\n");
        assertThat(request("/api/v1/accounts", operation).at("/header/0/value").asString())
                .isEqualTo("{{idempotencyKey}}");
    }

    @ParameterizedTest
    @CsvSource({"header, X-Channel", "query, channel", "cookie, session"})
    void rejectsRequiredParametersWithoutAValue(String in, String name) {
        assertFails("/api/v1/accounts", parameters("""
                {"name": "%s", "in": "%s", "required": true, "schema": {"type": "string"}}""".formatted(name, in)), name);
    }

    @Test
    void encodesQueryValues() {
        JsonNode url = request("/api/v1/accounts", parameters("""
                {"name": "q", "in": "query", "example": "Ana & José+1"},
                {"name": "accountId", "in": "query", "required": true, "schema": {"type": "string", "format": "uuid"}},
                {"name": "size", "in": "query", "schema": {"type": "integer", "default": 20}}""")).get("url");

        assertThat(url.get("raw").asString())
                .isEqualTo("{{baseUrl}}/api/v1/accounts?q=Ana%20%26%20Jos%C3%A9%2B1&accountId={{accountId}}&size=20");
        assertThat(url.at("/query/0/value").asString()).isEqualTo("Ana%20%26%20Jos%C3%A9%2B1");
    }

    @Test
    void readsTheQueryExampleFromTheSchema() {
        assertThat(request("/api/v1/accounts", parameters("""
                {"name": "currency", "in": "query", "required": true,
                 "schema": {"type": "string", "example": "PEN"}}""")).at("/url/raw").asString())
                .endsWith("?currency=PEN");
    }

    @Test
    void rejectsQueryObjects() {
        assertFails("/api/v1/accounts", parameters("""
                {"name": "filter", "in": "query", "required": true,
                 "schema": {"properties": {"a": {"type": "string", "example": "x"}}}}"""), "filter");
    }

    @Test
    void rejectsBodiesThatAreNotJson() {
        assertFails("/api/v1/accounts", """
                "requestBody": {"content": {"multipart/form-data": {"schema": {"type": "object"}}}},
                """ + NO_CONTENT, "multipart/form-data");
    }

    @Test
    void sendsListsOfIdsWithTheIdOfTheResource() {
        assertThat(sentBody("""
                {"properties": {"accountIds": {"type": "array", "items": {"type": "string", "format": "uuid"}}}}"""))
                .isEqualTo(json("{\"accountIds\": [\"{{accountId}}\"]}"));
    }

    @Test
    void prefersTheExampleOfTheFieldOverTheSharedSchema() {
        assertThat(sentBody("""
                {"properties": {"currency": {"$ref": "#/components/schemas/Currency", "example": "USD"}}}"""))
                .isEqualTo(json("{\"currency\": \"USD\"}"));
    }

    @Test
    void sendsTheExampleOfAMap() {
        assertThat(sentBody("""
                {"properties": {"labels": {"type": "object", "additionalProperties": {"type": "string"},
                    "example": {"color": "azul"}}}}"""))
                .isEqualTo(json("{\"labels\": {\"color\": \"azul\"}}"));
        assertFails("/api/v1/accounts", body("""
                {"properties": {"labels": {"type": "object", "additionalProperties": {"type": "string"}}}}"""),
                "labels", "example");
    }

    @Test
    void rejectsRecursiveSchemasWithoutAnExample() {
        assertFails("/api/v1/accounts", body("{\"$ref\": \"#/components/schemas/Node\"}"), "Node", "children");
    }

    @Test
    void namesTheEndpointThatFails() {
        assertFails("/api/v1/accounts", body("{\"properties\": {\"note\": {\"type\": \"string\"}}}"),
                "POST /accounts", "note");
    }

    private void assertFails(String path, String operation, String... reasons) {
        assertThatIllegalStateException().isThrownBy(() -> item(path, operation))
                .satisfies(e -> assertThat(e.getMessage()).contains(reasons));
    }

    private JsonNode sentBody(String schema) {
        return json(request("/api/v1/accounts", body(schema)).at("/body/raw").asString());
    }

    private JsonNode request(String path, String operation) {
        return item(path, operation).get("request");
    }

    private JsonNode item(String path, String operation) {
        JsonNode docs = json("""
                {"paths": {"%s": {"post": {"tags": ["test"], %s}}},
                 "components": {"schemas": {
                    "Currency": {"type": "string", "example": "PEN"},
                    "Node": {"properties": {"children": {"type": "array",
                        "items": {"$ref": "#/components/schemas/Node"}}}}}}}""".formatted(path, operation));
        return PostmanCollectionIT.JSON.<JsonNode>valueToTree(new PostmanCollection(docs, scripts).generate())
                .at("/item/0/item/0");
    }

    private static String parameters(String parameters) {
        return "\"parameters\": [" + parameters + "], " + NO_CONTENT;
    }

    private static String body(String schema) {
        return "\"requestBody\": {\"content\": {\"application/json\": {\"schema\": " + schema + "}}}, " + NO_CONTENT;
    }

    private static JsonNode json(String json) {
        return PostmanCollectionIT.JSON.readTree(json);
    }

    private void write(String name, String content) throws IOException {
        Files.writeString(scripts.resolve(name), content);
    }
}
