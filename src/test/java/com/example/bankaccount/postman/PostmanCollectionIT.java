package com.example.bankaccount.postman;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

import com.example.bankaccount.support.IntegrationTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.core.util.DefaultIndenter;
import tools.jackson.core.util.DefaultPrettyPrinter;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** Mantiene la colección de Postman al día con la API. */
@IntegrationTest
class PostmanCollectionIT {

    static final JsonMapper JSON = JsonMapper.builder()
            .enable(SerializationFeature.INDENT_OUTPUT)
            .defaultPrettyPrinter(new DefaultPrettyPrinter()
                    .withObjectIndenter(new DefaultIndenter("  ", "\n"))
                    .withArrayIndenter(new DefaultIndenter("  ", "\n")))
            .build();

    private static final Path COLLECTION = Path.of("postman/bank-account-api.postman_collection.json");
    private static final Path SCRIPTS = Path.of("postman/scripts");

    @Autowired
    MockMvc mvc;

    /** Si la API cambió, reescribe el archivo y falla una vez, para que el cambio se revise y se confirme. */
    @Test
    void theCollectionMatchesTheApi() throws Exception {
        String generated = JSON.writeValueAsString(new PostmanCollection(docs(), SCRIPTS).generate());
        JsonNode current = Files.exists(COLLECTION) ? JSON.readTree(Files.readString(COLLECTION)) : null;

        if (!JSON.readTree(generated).equals(current)) {
            Files.writeString(COLLECTION, generated + "\n");
            fail("La colección no estaba al día y se ha actualizado. Revisa y confirma " + COLLECTION);
        }
    }

    /** Swagger UI muestra "string" o 0 en los campos sin ejemplo. */
    @Test
    void everyFieldHasTestData() throws Exception {
        List<String> missing = new ArrayList<>();
        docs().at("/components/schemas").properties().stream()
                .filter(schema -> !schema.getKey().equals("Problem"))
                .forEach(schema -> schema.getValue().path("properties").properties().stream()
                        .filter(field -> Set.of("string", "integer", "number", "boolean")
                                .contains(field.getValue().path("type").asString("")))
                        // Swagger UI ya propone valores válidos para fechas e identificadores.
                        .filter(field -> !Set.of("uuid", "date", "date-time")
                                .contains(field.getValue().path("format").asString("")))
                        .filter(field -> !field.getValue().has("example"))
                        .forEach(field -> missing.add(schema.getKey() + "." + field.getKey())));

        assertThat(missing).as("Campos sin @Schema(example = ...)").isEmpty();
    }

    private JsonNode docs() throws Exception {
        return JSON.readTree(mvc.perform(get("/v3/api-docs")).andReturn().getResponse().getContentAsByteArray());
    }
}
