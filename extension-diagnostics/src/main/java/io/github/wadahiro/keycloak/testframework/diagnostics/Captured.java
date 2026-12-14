package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.keycloak.testframework.config.Config;

/** A bundle written during a test class. When the class ends, the browser artifacts the Playwright extension wrote for the same test are linked in. */
record Captured(Path directory, Summary summary) {

    static void finish(List<?> captured, DiagnosticsSettings settings) throws IOException {
        if (captured == null) return;
        Path playwright = Path.of(Config.get("kctf.playwright.output.dir", "target/playwright", String.class)).toAbsolutePath().normalize();
        for (Object entry : captured) {
            Captured test = (Captured) entry;
            Path theirs = FileNames.testDirectory(playwright, test.summary().className(), test.summary().method(), null);
            Map<String, String> links = new LinkedHashMap<>();
            Path parent = theirs.getParent();
            if (parent != null && Files.isDirectory(parent)) {
                try (var siblings = Files.list(parent)) {
                    for (Path candidate : (Iterable<Path>) siblings.filter(Files::isDirectory).sorted()::iterator) {
                        String name = candidate.getFileName().toString();
                        String base = theirs.getFileName().toString();
                        if (!name.equals(base) && !name.startsWith(base + "-")) continue;
                        for (String file : ReportWriter.filesUnder(candidate)) {
                            Path target = candidate.resolve(file);
                            links.put(candidate.getFileName() + "/" + file, test.directory().toAbsolutePath().normalize().relativize(target).toString().replace('\\', '/'));
                        }
                    }
                }
            }
            if (!links.isEmpty()) ReportWriter.writeTest(test.directory(), test.summary(), links);
        }
    }
}
