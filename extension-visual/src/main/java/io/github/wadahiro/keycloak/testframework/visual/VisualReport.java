package io.github.wadahiro.keycloak.testframework.visual;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.jboss.logging.Logger;

/**
 * Collects every check of this run that did not simply match and writes one HTML page next to the images, so a failed
 * CI run can be reviewed (and the new baseline approved) in one place: {@code <output dir>/report.html}.
 */
final class VisualReport {
    private static final Logger LOG = Logger.getLogger(VisualReport.class);
    private static final List<VisualResult> RESULTS = new ArrayList<>();
    private static int skipped;

    private VisualReport() {}

    static synchronized void add(VisualResult result, Path outputDir) {
        if (result.status() == VisualResult.Status.MATCH) return;
        if (result.status() == VisualResult.Status.SKIPPED) {
            skipped++;
            return;
        }
        RESULTS.removeIf(r -> r.name().equals(result.name()) && r.baseline().equals(result.baseline()));
        RESULTS.add(result);
        try {
            Files.createDirectories(outputDir);
            Files.writeString(outputDir.resolve("report.html"), render(outputDir), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOG.debug("Could not write the visual report", e);
        }
    }

    private static String render(Path dir) {
        StringBuilder h = new StringBuilder("<!doctype html><meta charset=utf-8><title>Visual report</title>"
                + "<style>body{font:14px sans-serif;margin:16px}.c{display:flex;gap:8px;margin-bottom:24px}"
                + ".c figure{margin:0}.c img{max-width:32vw;border:1px solid #ccc}pre{background:#f4f4f4;padding:8px;white-space:pre-wrap}</style>"
                + "<h1>Visual report</h1>");
        if (skipped > 0) h.append("<p><b>").append(skipped).append("</b> checks were captured but not compared (disabled or another environment).</p>");
        for (VisualResult r : RESULTS) {
            h.append("<h2>").append(esc(r.name())).append(" &mdash; ").append(r.status()).append("</h2>");
            if (!r.message().isEmpty()) h.append("<pre>").append(esc(r.message())).append("</pre>");
            h.append("<div class=c>");
            fig(h, dir, r.status() == VisualResult.Status.BASELINE_WRITTEN ? "old baseline" : "expected", r.expected());
            fig(h, dir, r.status() == VisualResult.Status.BASELINE_WRITTEN ? "new baseline" : "actual", r.actual());
            fig(h, dir, "diff", r.diff());
            h.append("</div>");
        }
        return h.toString();
    }

    private static void fig(StringBuilder h, Path dir, String label, Path image) {
        if (image == null) return;
        h.append("<figure><figcaption>").append(label).append("</figcaption><img src=\"")
                .append(esc(dir.relativize(image).toString().replace('\\', '/'))).append("\"></figure>");
    }

    private static String esc(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
