package com.example.bank.docs;

import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/** La documentación habla del código que existe: si uno de los dos cambia, estos tests avisan. */
class DocumentationTest {

    private static final Map<String, String> CONTEXTS =
            Map.of("Clientes", "customers", "Cuentas", "accounts", "Tarjetas", "cards");
    private static final Pattern LINK = Pattern.compile("]\\(([^)\\s]+)\\)");
    private static final Pattern HEADING = Pattern.compile("^#+ (.+)$", Pattern.MULTILINE);
    private static final Pattern CARD = Pattern.compile("^### (.+?)$(.*?)(?=^##|\\z)",
            Pattern.MULTILINE | Pattern.DOTALL);

    @Test
    void everyTermExistsInItsContext() {
        List<List<String>> glossary =
                Docs.table("03-lenguaje-ubicuo.md", "Término", "Código", "Contexto", "Significado");

        assertThat(glossary).hasSizeGreaterThanOrEqualTo(18).allSatisfy(term -> {
            assertThat(CONTEXTS).containsKey(term.get(2));
            assertThat(term.get(3)).isNotBlank();
            assertThat(Docs.code(term.get(1))).isNotEmpty()
                    .isSubsetOf(namesIn("com.example.bank." + CONTEXTS.get(term.get(2))));
        });
    }

    @Test
    void everyLinkAndPathExists() {
        assertThat(Docs.all()).hasSizeGreaterThanOrEqualTo(15).allSatisfy(document -> {
            String prose = Docs.prose(document);
            assertThat(LINK.matcher(prose).results().map(match -> match.group(1))
                    .filter(link -> !link.startsWith("https://")))
                    .allSatisfy(link -> assertLinkExists(document, link));
            assertThat(Docs.code(prose)).filteredOn(code -> code.startsWith("src/"))
                    .allSatisfy(path -> assertThat(Path.of(path)).exists());
        });
    }

    @Test
    void everyInvariantHasItsTest() {
        List<List<String>> invariants = Docs.table("05-modelo-tactico.md", "Invariante", "Responsable", "Test");

        assertThat(invariants).extracting(row -> row.get(0).substring(0, 2))
                .contains("I1", "I2", "I3", "I4", "I5", "I6", "I7");
        assertThat(invariants).allSatisfy(row ->
                assertThat(Docs.code(row.get(2))).isNotEmpty().allSatisfy(DocumentationTest::assertTestExists));
    }

    @Test
    void everyPatternCardIsComplete() {
        Map<String, String> cards = CARD.matcher(Docs.read("01-conceptos.md")).results()
                .collect(Collectors.toMap(match -> match.group(1), match -> match.group(2)));

        assertThat(cards).hasSizeGreaterThanOrEqualTo(13);
        cards.forEach((pattern, card) -> assertThat(card).as(pattern).contains("**Qué problema resuelve.** ",
                "**Teoría.** ", "**Cómo se representa.** ", "**En el código.** ", "**Qué pasaría sin él.** ",
                "**Cuándo no usarlo.** "));
    }

    /** Nombres de las clases del paquete, de sus métodos y de sus componentes. */
    private static Set<String> namesIn(String packageName) {
        JavaClasses classes = new ClassFileImporter().withImportOption(new ImportOption.DoNotIncludeTests())
                .importPackages(packageName);
        Set<String> names = new HashSet<>();
        classes.forEach(type -> {
            names.add(type.getSimpleName());
            type.getMethods().forEach(method -> names.add(method.getName()));
        });
        return names;
    }

    private static void assertLinkExists(Path document, String link) {
        String[] parts = link.split("#", 2);
        Path target = parts[0].isEmpty() ? document : document.resolveSibling(parts[0]).normalize();
        assertThat(target).as(link).exists();
        if (parts.length == 2) {
            assertThat(HEADING.matcher(Docs.prose(target)).results().map(match -> anchor(match.group(1))))
                    .as(link).contains(parts[1]);
        }
    }

    /** Como los crea GitHub: en minúsculas, sin signos y con guiones en lugar de espacios. */
    private static String anchor(String heading) {
        return Normalizer.normalize(heading, Normalizer.Form.NFC).toLowerCase()
                .replaceAll("[^\\p{L}\\p{N} _-]", "").replace(' ', '-');
    }

    private static void assertTestExists(String reference) throws IOException {
        String[] parts = reference.split("#");
        assertThat(parts).as(reference).hasSize(2);
        try (Stream<Path> files = Files.walk(Path.of("src/test/java"))) {
            List<Path> sources = files.filter(file -> file.endsWith(parts[0] + ".java")).toList();
            assertThat(sources).as(reference).hasSize(1);
            assertThat(Arrays.asList(Docs.read(sources.getFirst()).split("\\R")))
                    .as(reference).anyMatch(line -> line.contains(" void " + parts[1] + "("));
        }
    }
}
