package com.example.bank;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bank.support.PostgresContainerConfig;
import com.example.bank.support.TestAccounts;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Con un servidor HTTP real en un puerto libre. */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(PostgresContainerConfig.class)
class LiveApiIT {

    private static final JsonMapper JSON = new JsonMapper();
    private static final String DOCUMENTED_API = "API=http://localhost:8081/api/v1\n";

    @LocalServerPort
    int port;

    @Autowired
    TestAccounts accounts;

    @TempDir
    Path directory;

    @Test
    void simultaneousRequestsIssueASingleCard() throws Exception {
        String cards = "/accounts/" + accounts.open("PEN", "0") + "/cards";
        List<HttpResponse<String>> responses = new ArrayList<>();
        try (HttpClient client = HttpClient.newHttpClient()) {
            HttpRequest issue = HttpRequest.newBuilder(uri(cards)).POST(HttpRequest.BodyPublishers.noBody()).build();
            List<CompletableFuture<HttpResponse<String>>> pending = Collections.nCopies(10, issue).stream()
                    .map(request -> client.sendAsync(request, HttpResponse.BodyHandlers.ofString())).toList();
            for (CompletableFuture<HttpResponse<String>> response : pending) {
                responses.add(response.get(30, TimeUnit.SECONDS));
            }

            HttpResponse<String> list = client.send(HttpRequest.newBuilder(uri(cards)).build(),
                    HttpResponse.BodyHandlers.ofString());
            assertThat(JSON.readTree(list.body()).get("items")).hasSize(1);
        }

        assertThat(responses).filteredOn(response -> response.statusCode() == 201).hasSize(1);
        assertThat(responses).filteredOn(response -> response.statusCode() == 422).hasSize(9)
                .allSatisfy(response -> assertThat(response.body()).contains("ACTIVE_CARD_EXISTS"));
    }

    /** Ejecuta el recorrido del README tal como está escrito; solo cambia el puerto. */
    @Test
    @DisabledOnOs(OS.WINDOWS)
    void theReadmeWalkthroughWorks() throws Exception {
        List<JsonNode> responses = runWalkthrough().lines().filter(line -> !line.isBlank())
                .map(JSON::readTree).toList();

        assertThat(responses).hasSize(26);
        assertField(responses.get(0), "balanceAfter", "150.00");
        assertField(responses.get(1), "balanceAfter", "120.00");
        assertField(responses.get(2), "amount", "50.00");
        assertField(responses.get(3), "balance", "70.00");
        assertThat(responses.get(4).get("items")).hasSize(3);
        assertField(responses.get(5), "code", "INSUFFICIENT_FUNDS");
        assertThat(responses.get(6).get("cardNumber").asString()).matches("[0-9]{16}");
        assertField(responses.get(7), "status", "BLOCKED");
        assertField(responses.get(8), "status", "ACTIVE");

        assertField(responses.get(9), "status", "FROZEN");
        assertThat(responses.get(10).at("/blockReasons/0").asString()).isEqualTo("ACCOUNT_FROZEN");
        assertField(responses.get(11), "code", "ACCOUNT_FROZEN");
        assertField(responses.get(12), "status", "ACTIVE");

        assertField(responses.get(13), "balanceAfter", "6070.00");
        assertField(responses.get(14), "balanceAfter", "1150.00");
        assertField(responses.get(15), "code", "DAILY_LIMIT_EXCEEDED");

        assertField(responses.get(16), "status", "SUSPENDED");
        assertThat(responses.get(17).at("/items/0/status").asString()).isEqualTo("FROZEN");
        assertField(responses.get(18), "status", "BLOCKED");
        assertField(responses.get(19), "status", "ACTIVE");

        assertField(responses.get(20), "code", "ACCOUNT_NOT_EMPTY");
        assertField(responses.get(21), "balanceAfter", "0.00");
        assertField(responses.get(22), "status", "CLOSED");

        assertField(responses.get(23), "status", "CANCELLED");
        assertThat(responses.get(24).at("/items/0/maskedNumber").asString()).startsWith("**** **** **** ");
        assertField(responses.get(25), "maskedPhone", "******333");
    }

    private static void assertField(JsonNode response, String field, String expected) {
        assertThat(response.get(field)).as("%s en %s", field, response).isNotNull();
        assertThat(response.get(field).asString()).isEqualTo(expected);
    }

    private String runWalkthrough() throws IOException, InterruptedException {
        Matcher block = Pattern.compile("## Recorrido con curl\\s+```bash\\n(.*?)```", Pattern.DOTALL)
                .matcher(Files.readString(Path.of("README.md")));
        assertThat(block.find()).as("Recorrido con curl en README.md").isTrue();
        assertThat(block.group(1)).startsWith(DOCUMENTED_API);
        Path script = Files.writeString(directory.resolve("walkthrough.sh"), "set -euo pipefail\n"
                + block.group(1).replace(DOCUMENTED_API, "API=" + uri("") + "\n"));
        Path output = directory.resolve("output.txt");

        Process process = new ProcessBuilder("bash", "-c", "bash \"$1\" 2>&1 | cat > \"$2\"; exit ${PIPESTATUS[0]}",
                "bash", script.toString(), output.toString()).start();
        try {
            assertThat(process.waitFor(60, TimeUnit.SECONDS)).as("El recorrido termina").isTrue();
        } finally {
            process.destroyForcibly();
        }
        String text = Files.readString(output);
        assertThat(process.exitValue()).as(text).isZero();
        return text;
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + "/api/v1" + path);
    }
}
