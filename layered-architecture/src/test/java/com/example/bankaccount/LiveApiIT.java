package com.example.bankaccount;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bankaccount.application.AccountService;
import com.example.bankaccount.domain.Currency;
import com.example.bankaccount.domain.CustomerRepository;
import com.example.bankaccount.support.PostgresContainerConfig;
import com.example.bankaccount.support.TestCustomers;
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
import java.util.UUID;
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
    private static final String DOCUMENTED_API = "API=http://localhost:8080/api/v1\n";

    @LocalServerPort
    int port;

    @Autowired
    AccountService accounts;

    @Autowired
    CustomerRepository customers;

    @TempDir
    Path directory;

    @Test
    void simultaneousRequestsIssueASingleCard() throws Exception {
        UUID customer = customers.save(TestCustomers.customer("Ana", "Pérez")).getId();
        String cards = "/accounts/" + accounts.open(customer, Currency.PEN).getId() + "/cards";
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

        assertThat(responses).hasSize(13);
        assertThat(responses.get(0).get("balanceAfter").asString()).isEqualTo("150.00");
        assertThat(responses.get(1).get("balanceAfter").asString()).isEqualTo("120.00");
        assertThat(responses.get(2).get("amount").asString()).isEqualTo("50.00");
        assertThat(responses.get(3).get("balance").asString()).isEqualTo("70.00");
        assertThat(responses.get(4).get("items")).hasSize(3);
        assertThat(responses.get(5).get("code").asString()).isEqualTo("INSUFFICIENT_FUNDS");
        assertThat(responses.get(6).get("cardNumber").asString()).matches("[0-9]{16}");
        assertThat(responses.subList(7, 10)).extracting(card -> card.get("status").asString())
                .containsExactly("BLOCKED", "ACTIVE", "CANCELLED");
        assertThat(responses.get(10).at("/items/0/maskedNumber").asString()).startsWith("**** **** **** ");
        assertThat(responses.get(11).at("/items/0/balance").asString()).isEqualTo("70.00");
        assertThat(responses.get(12).get("maskedPhone").asString()).isEqualTo("******333");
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
