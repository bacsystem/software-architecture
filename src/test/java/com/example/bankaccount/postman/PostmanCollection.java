package com.example.bankaccount.postman;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import tools.jackson.databind.JsonNode;

/**
 * Genera la colección de Postman a partir del documento OpenAPI. Los identificadores se convierten en
 * variables ({@code /accounts/{id}} usa {@code {{accountId}}}) y el resto de los datos sale de los ejemplos.
 * Cada petición lleva su pre-request y su post-response; los pasos propios de un endpoint se añaden en
 * {@code postman/scripts/<método>-<ruta>.pre-request.js} o {@code .post-response.js}.
 */
class PostmanCollection {

    private static final String SCHEMA = "https://schema.getpostman.com/json/collection/v2.1.0/collection.json";
    private static final String API_PREFIX = "/api/v1";
    private static final String COLLECTION_SCRIPT = "collection.pre-request.js";
    private static final Set<String> METHODS = Set.of("get", "post", "put", "patch", "delete");
    private static final Pattern PATH_VARIABLE = Pattern.compile("\\{(\\w+)}");
    private static final Pattern VARIABLE = Pattern.compile("\\{\\{(\\w+)}}");

    private final JsonNode docs;
    private final Path scripts;
    private final Set<String> usedScripts = new TreeSet<>(Set.of(COLLECTION_SCRIPT));

    PostmanCollection(JsonNode docs, Path scripts) {
        this.docs = docs;
        this.scripts = scripts;
    }

    Map<String, Object> generate() {
        Map<String, List<Map<String, Object>>> folders = new TreeMap<>();
        Set<String> variables = new TreeSet<>();
        for (Endpoint endpoint : endpoints()) {
            folders.computeIfAbsent(endpoint.folder(), folder -> new ArrayList<>()).add(item(endpoint, variables));
        }
        requireNoUnusedScripts();
        variables.remove("baseUrl");

        List<Map<String, Object>> variableList = new ArrayList<>();
        variableList.add(ordered("key", "baseUrl", "value", "http://localhost:8080"));
        variables.forEach(name -> variableList.add(ordered("key", name, "value", "")));
        return ordered(
                "info", ordered("name", "API de cuenta bancaria", "schema", SCHEMA),
                "item", folders.entrySet().stream()
                        .map(folder -> ordered("name", folder.getKey(), "item", folder.getValue())).toList(),
                "event", List.of(event("prerequest", script(COLLECTION_SCRIPT))),
                "variable", variableList);
    }

    private record Endpoint(String method, String path, JsonNode operation) {

        String folder() {
            String tag = operation.at("/tags/0").asString().replace("-controller", "");
            return Character.toUpperCase(tag.charAt(0)) + tag.substring(1);
        }

        String shortPath() {
            return path.startsWith(API_PREFIX) ? path.substring(API_PREFIX.length()) : path;
        }

        String scriptName() {
            return method + shortPath().replaceAll("[{}]", "").replace('/', '-');
        }
    }

    private List<Endpoint> endpoints() {
        List<Endpoint> endpoints = new ArrayList<>();
        docs.get("paths").properties().forEach(path -> path.getValue().properties().stream()
                .filter(operation -> METHODS.contains(operation.getKey()))
                .forEach(operation -> endpoints.add(
                        new Endpoint(operation.getKey(), path.getKey(), operation.getValue()))));
        endpoints.sort(Comparator.comparing(Endpoint::path).thenComparing(Endpoint::method));
        return endpoints;
    }

    private Map<String, Object> item(Endpoint endpoint, Set<String> variables) {
        String ownPreRequest = script(endpoint.scriptName() + ".pre-request.js");
        Map<String, Object> request = ordered("method", endpoint.method().toUpperCase(), "header", List.of(),
                "url", url(endpoint));
        String used = request.get("url").toString();
        JsonNode body = endpoint.operation().at("/requestBody/content/application~1json/schema");
        if (!body.isMissingNode()) {
            String json = body(body, ownPreRequest);
            request.put("body", ordered("mode", "raw", "raw", json,
                    "options", ordered("raw", ordered("language", "json"))));
            used += json;
        }
        Set<String> needed = new TreeSet<>();
        VARIABLE.matcher(used).results().map(match -> match.group(1)).forEach(needed::add);
        // Las que asigna el propio script son temporales y no se guardan en la colección.
        needed.removeIf(name -> setsVariable(ownPreRequest, name));
        variables.addAll(needed);
        needed.remove("baseUrl");
        return ordered("name", endpoint.method().toUpperCase() + " " + endpoint.shortPath(),
                "event", List.of(
                        event("prerequest", checkVariables(needed) + ownPreRequest),
                        event("test", checkResponse(endpoint)
                                + script(endpoint.scriptName() + ".post-response.js"))),
                "request", request);
    }

    private Map<String, Object> url(Endpoint endpoint) {
        List<String> segments = new ArrayList<>();
        for (String segment : endpoint.path().substring(1).split("/")) {
            Matcher variable = PATH_VARIABLE.matcher(segment);
            segments.add(variable.matches()
                    ? "{{" + variableName(variable.group(1), segments.getLast()) + "}}" : segment);
        }
        List<Map<String, Object>> query = new ArrayList<>();
        for (JsonNode parameter : endpoint.operation().path("parameters")) {
            if (parameter.path("in").asString().equals("query")) {
                JsonNode value = parameter.at("/schema/default").isMissingNode()
                        ? parameter.path("example") : parameter.at("/schema/default");
                if (value.isMissingNode() && parameter.path("required").asBoolean()) {
                    throw new IllegalStateException("Falta un ejemplo para el parámetro "
                            + parameter.get("name").asString() + " de " + endpoint.path());
                }
                if (!value.isMissingNode()) {
                    query.add(ordered("key", parameter.get("name").asString(), "value", value.asString()));
                }
            }
        }
        String raw = "{{baseUrl}}/" + String.join("/", segments);
        Map<String, Object> url = ordered("raw", raw, "host", List.of("{{baseUrl}}"), "path", segments);
        if (!query.isEmpty()) {
            url.put("raw", raw + "?" + String.join("&",
                    query.stream().map(entry -> entry.get("key") + "=" + entry.get("value")).toList()));
            url.put("query", query);
        }
        return url;
    }

    /** {@code id} toma el nombre del recurso que lo precede: {@code accounts/{id}} es accountId. */
    private static String variableName(String parameter, String previousSegment) {
        return parameter.equals("id") ? idOf(previousSegment) : parameter;
    }

    private static String idOf(String collection) {
        String singular = collection.replaceAll("ies$", "y").replaceAll("(ch|sh|ss|x)es$", "$1");
        return (singular.equals(collection) ? collection.replaceAll("s$", "") : singular) + "Id";
    }

    private String body(JsonNode schema, String ownPreRequest) {
        return PostmanCollectionIT.JSON.writeValueAsString(value("", schema, ownPreRequest));
    }

    private Object value(String name, JsonNode schema, String ownPreRequest) {
        JsonNode resolved = resolve(schema);
        if (resolved.has("properties")) {
            Map<String, Object> values = new LinkedHashMap<>();
            resolved.get("properties").properties().forEach(property ->
                    values.put(property.getKey(), value(property.getKey(), property.getValue(), ownPreRequest)));
            return values;
        }
        if (resolved.has("items")) {
            return List.of(value(name, resolved.get("items"), ownPreRequest));
        }
        if (resolved.path("format").asString("").equals("uuid") || setsVariable(ownPreRequest, name)) {
            return "{{" + name + "}}";
        }
        if (!resolved.has("example")) {
            throw new IllegalStateException("Falta @Schema(example = ...) en el campo " + name);
        }
        return resolved.get("example");
    }

    private JsonNode resolve(JsonNode schema) {
        return schema.has("$ref") ? docs.at(schema.get("$ref").asString().substring(1)) : schema;
    }

    private static boolean setsVariable(String script, String name) {
        return script.contains("pm.variables.set('" + name + "'");
    }

    private static String checkVariables(Set<String> names) {
        if (names.isEmpty()) {
            return "";
        }
        return """
                // El script de la colección prepara los datos; aquí se comprueba que estén.
                ['%s'].forEach((name) => {
                    if (!pm.variables.get(name)) {
                        throw new Error(`Falta la variable ${name}: envía antes la petición que la crea`);
                    }
                });
                """.formatted(String.join("', '", names));
    }

    private String checkResponse(Endpoint endpoint) {
        Map.Entry<String, JsonNode> success = endpoint.operation().get("responses").properties().stream()
                .filter(response -> response.getKey().startsWith("2")).findFirst().orElseThrow();
        String status = success.getKey();
        StringBuilder script = new StringBuilder("""
                pm.test('Responde %1$s', () => {
                    pm.response.to.have.status(%1$s);
                });
                """.formatted(status));
        JsonNode content = success.getValue().path("content");
        if (content.isEmpty()) {
            return script.toString();
        }
        JsonNode properties = resolve(content.iterator().next().path("schema")).path("properties");
        if (!properties.isEmpty()) {
            script.append("""
                    pm.test('Devuelve los campos documentados', () => {
                        pm.expect(pm.response.json()).to.have.all.keys('%s');
                    });
                    """.formatted(String.join("', '", properties.propertyNames())));
        }
        String last = endpoint.path().substring(endpoint.path().lastIndexOf('/') + 1);
        if (endpoint.method().equals("post") && properties.path("id").path("format").asString("").equals("uuid")
                && status.equals("201")) {
            script.append("""
                    // Las demás peticiones usan el recurso recién creado.
                    if (pm.response.code === 201) {
                        pm.collectionVariables.set('%s', pm.response.json().id);
                    }
                    """.formatted(idOf(last)));
        }
        return script.toString();
    }

    private static Map<String, Object> event(String listen, String script) {
        String code = script.isEmpty() ? "// Esta petición no necesita preparación.\n" : script;
        return ordered("listen", listen,
                "script", ordered("type", "text/javascript", "exec", code.lines().toList()));
    }

    private String script(String name) {
        Path file = scripts.resolve(name);
        if (!Files.exists(file)) {
            return "";
        }
        usedScripts.add(name);
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Un script sin endpoint suele ser una ruta que cambió: sus pasos se perderían sin avisar. */
    private void requireNoUnusedScripts() {
        try (Stream<Path> files = Files.list(scripts)) {
            List<String> unused = files.map(file -> file.getFileName().toString())
                    .filter(name -> name.endsWith(".js") && !usedScripts.contains(name)).sorted().toList();
            if (!unused.isEmpty()) {
                throw new IllegalStateException("Scripts de Postman sin endpoint: " + unused);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<String, Object> ordered(Object... entries) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            map.put((String) entries[i], entries[i + 1]);
        }
        return map;
    }
}
