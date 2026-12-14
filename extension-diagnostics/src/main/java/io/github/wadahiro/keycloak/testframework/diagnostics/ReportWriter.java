package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

/** Writes {@code summary.json} and a self-contained {@code index.html}. Links are relative, so any CI's artifact browser can follow them. */
final class ReportWriter {
    private static final ObjectMapper JSON = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

    private ReportWriter() {}

    static void writeTest(Path directory, Summary summary, Map<String, String> externalLinks) throws IOException {
        Files.writeString(directory.resolve("summary.json"), JSON.writeValueAsString(summary), StandardCharsets.UTF_8);
        StringBuilder html = new StringBuilder(page(summary.test()));
        html.append("<h1>").append(esc(summary.test())).append("</h1>\n");
        html.append("<p class=\"").append(summary.outcome().equals("FAILED") ? "bad" : "ok").append("\">")
                .append(esc(summary.outcome())).append(" &middot; ").append(esc(summary.time())).append("</p>\n");
        if (summary.exception() != null) {
            html.append("<pre>").append(esc(summary.exception())).append(summary.message() == null ? "" : ": " + esc(summary.message())).append("</pre>\n");
        }
        html.append("<h2>Files</h2>\n<ul>\n");
        for (Map.Entry<String, Long> file : summary.files().entrySet()) {
            html.append("<li><a href=\"").append(attr(file.getKey())).append("\">").append(esc(file.getKey())).append("</a> (")
                    .append(file.getValue()).append(" bytes)</li>\n");
        }
        html.append("</ul>\n");
        if (!externalLinks.isEmpty()) {
            html.append("<h2>Browser artifacts</h2>\n<ul>\n");
            externalLinks.forEach((label, link) -> html.append("<li><a href=\"").append(attr(link)).append("\">").append(esc(label)).append("</a></li>\n"));
            html.append("</ul>\n");
        }
        if (!summary.notes().isEmpty()) {
            html.append("<h2>Notes</h2>\n<ul>\n");
            summary.notes().forEach(note -> html.append("<li>").append(esc(note)).append("</li>\n"));
            html.append("</ul>\n");
        }
        html.append("</body></html>\n");
        Files.writeString(directory.resolve("index.html"), html, StandardCharsets.UTF_8);
    }

    /** {@code <root>/index.html}: every bundle under the root, found by reading their {@code summary.json}. */
    static void writeRoot(Path root) throws IOException {
        if (!Files.isDirectory(root)) return;
        Map<String, Summary> tests = new TreeMap<>();
        try (Stream<Path> found = Files.walk(root, 3)) {
            for (Path file : (Iterable<Path>) found.filter(p -> p.getFileName().toString().equals("summary.json"))::iterator) {
                try {
                    Summary summary = JSON.readValue(file.toFile(), Summary.class);
                    tests.put(root.relativize(file.getParent()).toString().replace('\\', '/'), summary);
                } catch (IOException unreadable) {
                    // a bundle another process is still writing
                }
            }
        }
        StringBuilder html = new StringBuilder(page("Keycloak test diagnostics"));
        html.append("<h1>Keycloak test diagnostics</h1>\n<ul>\n");
        tests.forEach((path, summary) -> html.append("<li><a href=\"").append(attr(path)).append("/index.html\">").append(esc(summary.test()))
                .append("</a> &mdash; ").append(esc(summary.outcome())).append(summary.exception() == null ? "" : " &middot; " + esc(summary.exception())).append("</li>\n"));
        html.append("</ul>\n</body></html>\n");
        Files.writeString(root.resolve("index.html"), html, StandardCharsets.UTF_8);
    }

    static List<String> filesUnder(Path directory) throws IOException {
        List<String> names = new ArrayList<>();
        if (!Files.isDirectory(directory)) return names;
        try (Stream<Path> found = Files.walk(directory)) {
            found.filter(Files::isRegularFile).sorted().forEach(p -> names.add(directory.relativize(p).toString().replace('\\', '/')));
        }
        return names;
    }

    private static String page(String title) {
        return "<!doctype html><html><head><meta charset=\"utf-8\"><title>" + esc(title) + "</title><style>"
                + "body{font:14px/1.5 system-ui,sans-serif;margin:2rem;max-width:60rem}pre{background:#f4f4f4;padding:1rem;overflow:auto}"
                + ".bad{color:#b00020;font-weight:600}.ok{color:#1b5e20;font-weight:600}</style></head><body>\n";
    }

    private static String esc(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String attr(String text) {
        return esc(text).replace(" ", "%20");
    }
}
