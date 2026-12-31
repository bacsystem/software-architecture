package com.example.bank.docs;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Lee los documentos de la carpeta docs. */
final class Docs {

    static final Path FOLDER = Path.of("docs");

    private static final Pattern CODE = Pattern.compile("`([^`]+)`");
    private static final Pattern FENCED = Pattern.compile("^```.*?^```$", Pattern.MULTILINE | Pattern.DOTALL);

    private Docs() {
    }

    static List<Path> all() {
        try (Stream<Path> files = Files.walk(FOLDER)) {
            return files.filter(file -> file.toString().endsWith(".md")).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String read(String name) {
        return read(FOLDER.resolve(name));
    }

    static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Sin los diagramas ni los ejemplos de código. */
    static String prose(Path file) {
        return FENCED.matcher(read(file)).replaceAll("");
    }

    /** Filas, sin la cabecera, de la tabla que tiene exactamente esas columnas. */
    static List<List<String>> table(String document, String... columns) {
        List<List<String>> rows = new ArrayList<>();
        boolean inside = false;
        for (String line : read(document).lines().toList()) {
            if (!line.startsWith("|")) {
                inside = false;
            } else if (inside) {
                rows.add(cells(line));
            } else {
                inside = cells(line).equals(List.of(columns));
            }
        }
        if (rows.isEmpty()) {
            throw new AssertionError("Falta en " + document + " la tabla " + Arrays.toString(columns));
        }
        // La primera es la línea de guiones.
        return rows.subList(1, rows.size());
    }

    private static List<String> cells(String line) {
        return Arrays.stream(line.substring(1).split("\\|")).map(String::strip).toList();
    }

    static List<String> code(String text) {
        return CODE.matcher(text).results().map((MatchResult match) -> match.group(1)).toList();
    }
}
