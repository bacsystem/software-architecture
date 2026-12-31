package com.example.bankaccount.postman;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
 * Si no puede crear una petición que funcione, falla y dice qué falta.
 */
class PostmanCollection {

    private static final String SCHEMA = "https://schema.getpostman.com/json/collection/v2.1.0/collection.json";
    private static final String API_PREFIX = "/api/v1";
    private static final String COLLECTION_SCRIPT = "collection.pre-request.js";
    private static final Set<String> METHODS = Set.of("get", "post", "put", "patch", "delete");
    private static final Pattern PATH_VARIABLE = Pattern.compile("\\{([^{}]+)}");
    private static final Pattern VARIABLE = Pattern.compile("\\{\\{(\\w+)}}");

    private static final Pattern PREREQUISITES =
            Pattern.compile("^const prerequisites = \\{\\R(.*?)^};", Pattern.MULTILINE | Pattern.DOTALL);
    private static final Pattern PREREQUISITE = Pattern.compile("^ {4}(\\w+):", Pattern.MULTILINE);

    private final JsonNode docs;
    private final Path scripts;
    private final Set<String> prerequisites;
    private final Set<String> usedScripts = new TreeSet<>(Set.of(COLLECTION_SCRIPT));

    PostmanCollection(JsonNode docs, Path scripts) {
        this.docs = docs;
        this.scripts = scripts;
        this.prerequisites = prerequisites(script(COLLECTION_SCRIPT));
    }

    Map<String, Object> generate() {
        Map<String, List<Map<String, Object>>> folders = new TreeMap<>();
        Set<String> variables = new TreeSet<>();
        for (Endpoint endpoint : endpoints()) {
            try {
                folders.computeIfAbsent(endpoint.folder(), folder -> new ArrayList<>()).add(item(endpoint, variables));
            } catch (IllegalStateException e) {
                throw new IllegalStateException("No se puede generar " + endpoint.name() + ": " + e.getMessage(), e);
            }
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

        String name() {
            return method.toUpperCase(Locale.ROOT) + " " + shortPath();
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
        Map<String, Object> request = ordered("method", endpoint.method().toUpperCase(Locale.ROOT),
                "header", parameters(endpoint, "header", ownPreRequest), "url", url(endpoint, ownPreRequest));
        if (!parameters(endpoint, "cookie", ownPreRequest).isEmpty()) {
            throw new IllegalStateException("no admite parámetros en cookies");
        }
        String used = request.get("header").toString() + request.get("url");
        String json = body(endpoint, ownPreRequest);
        if (json != null) {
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
        requirePrerequisites(needed);
        return ordered("name", endpoint.name(),
                "event", List.of(
                        event("prerequest", checkVariables(needed) + ownPreRequest),
                        event("test", checkResponse(endpoint)
                                + script(endpoint.scriptName() + ".post-response.js"))),
                "request", request);
    }

    private Map<String, Object> url(Endpoint endpoint, String ownPreRequest) {
        List<String> segments = new ArrayList<>();
        for (String segment : endpoint.path().substring(1).split("/")) {
            Matcher variable = PATH_VARIABLE.matcher(segment);
            if (variable.matches()) {
                segments.add(reference(pathVariable(variable.group(1), segments)));
            } else if (segment.contains("{")) {
                throw new IllegalStateException("no sabe rellenar el segmento " + segment);
            } else {
                segments.add(segment);
            }
        }
        List<Map<String, Object>> query = parameters(endpoint, "query", ownPreRequest);
        query.forEach(entry -> entry.computeIfPresent("value", (key, value) -> encode((String) value)));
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
    private static String pathVariable(String parameter, List<String> previousSegments) {
        if (!parameter.equals("id")) {
            return camelCase(parameter);
        }
        if (previousSegments.isEmpty() || previousSegments.getLast().startsWith("{")) {
            throw new IllegalStateException("{id} necesita delante el nombre de su recurso, como accounts/{id}");
        }
        return idOf(previousSegments.getLast());
    }

    /** Parámetros con valor. Los opcionales que no lo tienen se omiten. */
    private List<Map<String, Object>> parameters(Endpoint endpoint, String in, String ownPreRequest) {
        List<Map<String, Object>> parameters = new ArrayList<>();
        for (JsonNode reference : endpoint.operation().path("parameters")) {
            JsonNode parameter = resolve(reference);
            if (parameter.path("in").asString().equals(in)) {
                String name = parameter.get("name").asString();
                String value = parameterValue(name, parameter, ownPreRequest);
                if (value != null) {
                    parameters.add(ordered("key", name, "value", value));
                } else if (parameter.path("required").asBoolean()) {
                    throw new IllegalStateException("falta un valor simple para el parámetro " + name
                            + ": pon @Parameter(example = ...) o asigna la variable " + camelCase(name)
                            + " en su pre-request");
                }
            }
        }
        return parameters;
    }

    private String parameterValue(String name, JsonNode parameter, String ownPreRequest) {
        if (setsVariable(ownPreRequest, camelCase(name))) {
            return reference(camelCase(name));
        }
        JsonNode schema = resolve(parameter.path("schema"));
        for (JsonNode value : List.of(schema.path("default"), parameter.path("example"), schema.path("example"))) {
            if (value.isValueNode()) {
                return value.asString();
            }
        }
        return isUuid(schema) && parameter.path("required").asBoolean() ? reference(camelCase(name)) : null;
    }

    /** Postman no codifica {@code &} ni {@code +}, y las variables se deben conservar. */
    private static String encode(String value) {
        return VARIABLE.matcher(value).matches()
                ? value : URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static String idOf(String collection) {
        return singular(camelCase(collection)) + "Id";
    }

    private static String singular(String plural) {
        String singular = plural.replaceAll("ies$", "y").replaceAll("(ch|sh|ss|x)es$", "$1");
        return singular.equals(plural) ? plural.replaceAll("s$", "") : singular;
    }

    /** Postman admite guiones en las variables, pero así se llaman igual en la ruta, el cuerpo y los scripts. */
    private static String camelCase(String name) {
        String camelCase = Pattern.compile("[^A-Za-z0-9]+(\\w?)").matcher(name)
                .replaceAll(match -> match.group(1).toUpperCase(Locale.ROOT));
        return camelCase.isEmpty() ? "" : Character.toLowerCase(camelCase.charAt(0)) + camelCase.substring(1);
    }

    private static String reference(String variable) {
        return "{{" + variable + "}}";
    }

    private static boolean isUuid(JsonNode schema) {
        return schema.path("format").asString("").equals("uuid");
    }

    /** El JSON del cuerpo, o {@code null} si el endpoint no lo tiene. */
    private String body(Endpoint endpoint, String ownPreRequest) {
        JsonNode content = resolve(endpoint.operation().path("requestBody")).path("content");
        if (content.isEmpty()) {
            return null;
        }
        if (!content.has("application/json")) {
            throw new IllegalStateException("solo admite cuerpos application/json, no "
                    + String.join(", ", content.propertyNames()));
        }
        return PostmanCollectionIT.JSON.writeValueAsString(
                value("", content.get("application/json").path("schema"), ownPreRequest, List.of()));
    }

    /** {@code parents} son los esquemas que contienen a este, para detectar los que se contienen a sí mismos. */
    private Object value(String name, JsonNode schema, String ownPreRequest, List<String> parents) {
        // El ejemplo del campo gana al del esquema compartido al que apunta.
        if (schema.has("$ref") && schema.has("example")) {
            return schema.get("example");
        }
        if (schema.has("$ref")) {
            String reference = schema.get("$ref").asString();
            if (parents.contains(reference)) {
                throw new IllegalStateException("el esquema " + reference.substring(reference.lastIndexOf('/') + 1)
                        + " se contiene a sí mismo: falta @Schema(example = ...) en el campo " + name);
            }
            List<String> path = new ArrayList<>(parents);
            path.add(reference);
            return value(name, resolve(schema), ownPreRequest, path);
        }
        if (schema.has("properties")) {
            Map<String, Object> values = new LinkedHashMap<>();
            schema.get("properties").properties().forEach(property -> values.put(property.getKey(),
                    value(property.getKey(), property.getValue(), ownPreRequest, parents)));
            return values;
        }
        if (schema.has("items") && !schema.has("example")) {
            // Una lista de identificadores usa el del recurso: accountIds lleva accountId.
            boolean ids = isUuid(resolve(schema.get("items"))) && !setsVariable(ownPreRequest, camelCase(name));
            return List.of(value(ids ? singular(name) : name, schema.get("items"), ownPreRequest, parents));
        }
        String variable = camelCase(name);
        if (!variable.isEmpty() && (isUuid(schema) || setsVariable(ownPreRequest, variable))) {
            return reference(variable);
        }
        if (!schema.has("example")) {
            throw new IllegalStateException("falta @Schema(example = ...) en "
                    + (name.isEmpty() ? "el cuerpo" : "el campo " + name));
        }
        return schema.get("example");
    }

    private JsonNode resolve(JsonNode schema) {
        return schema.has("$ref") ? docs.at(schema.get("$ref").asString().substring(1)) : schema;
    }

    private static boolean setsVariable(String script, String name) {
        return script.contains("pm.variables.set('" + name + "'");
    }

    private static Set<String> prerequisites(String collectionScript) {
        Matcher block = PREREQUISITES.matcher(collectionScript);
        if (!block.find()) {
            throw new IllegalStateException("Falta const prerequisites = {...}; en " + COLLECTION_SCRIPT);
        }
        Set<String> names = new TreeSet<>();
        PREREQUISITE.matcher(block.group(1)).results().map(match -> match.group(1)).forEach(names::add);
        return names;
    }

    /** Sin su paso de preparación, la petición solo funcionaría si otra guardó antes la variable. */
    private void requirePrerequisites(Set<String> needed) {
        List<String> missing = needed.stream().filter(name -> !prerequisites.contains(name)).toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("nada crea " + missing + ": añade su paso a prerequisites en "
                    + COLLECTION_SCRIPT + " o asígnala con pm.variables.set en el pre-request del endpoint");
        }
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
                .filter(response -> response.getKey().startsWith("2")).findFirst()
                .orElseThrow(() -> new IllegalStateException("no documenta ninguna respuesta 2xx"));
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
        if (endpoint.method().equals("post") && !last.startsWith("{") && properties.path("id").path("format").asString("").equals("uuid")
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
