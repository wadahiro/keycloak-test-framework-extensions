package io.github.wadahiro.keycloak.testframework.visual;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.imageio.ImageIO;

import org.jboss.logging.Logger;

/**
 * Writes {@code <output dir>/report.html}, listing every check of this run that did not simply match, so a failed CI run
 * can be reviewed in one place. Images, styles and script are inlined, so the file can be passed on by itself.
 */
final class VisualReport {
    private static final Logger LOG = Logger.getLogger(VisualReport.class);
    /** Output directory, then baseline path, so that a retried check replaces its earlier outcome. */
    private static final Map<Path, Map<Path, Entry>> RUNS = new HashMap<>();

    /** {@code item} is what the page shows, built once because it embeds the images; null for a check not listed. */
    private record Entry(VisualResult.Status status, Map<String, Object> item) {}

    private VisualReport() {}

    static synchronized void add(VisualResult result, ReportDetail detail, Path outputDir) {
        Map<Path, Entry> run = RUNS.computeIfAbsent(outputDir, d -> new LinkedHashMap<>());
        try {
            VisualResult.Status status = result.status();
            boolean listed = status != VisualResult.Status.MATCH && status != VisualResult.Status.SKIPPED;
            Entry previous = run.put(result.baseline(), new Entry(status, listed ? item(result, detail) : null));
            // A run where everything matches writes no report, but an earlier failure must not stay after a retry.
            if (run.values().stream().allMatch(e -> e.item() == null) && (previous == null || previous.item() == null)) return;
            Files.createDirectories(outputDir);
            Files.writeString(outputDir.resolve("report.html"), render(run.values().stream().toList()), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException e) {
            // the report is a convenience and must never change the outcome of a test
            LOG.warn("Could not write the visual report", e);
        }
    }

    private static String render(List<Entry> entries) throws IOException {
        // the data goes in last, so that nothing in it is read as a placeholder
        return resource("report.html")
                .replace("/*{{css}}*/", resource("report.css"))
                .replace("/*{{js}}*/", resource("report.js"))
                .replace("{{data}}", data(entries));
    }

    private static String resource(String name) throws IOException {
        try (InputStream in = VisualReport.class.getResourceAsStream("report/" + name)) {
            if (in == null) throw new IOException("Missing report resource " + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String data(List<Entry> entries) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Entry e : entries) counts.merge(e.status().name(), 1, Integer::sum);
        return json(Map.of("counts", counts, "items", entries.stream().map(Entry::item).filter(Objects::nonNull).toList()));
    }

    private static Map<String, Object> item(VisualResult r, ReportDetail d) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("runtime", d.runtime());
        m.put("name", r.name());
        m.put("status", r.status().name());
        m.put("percent", VisualEngine.percent(r.differentPercent()));
        m.put("allowed", VisualEngine.percent(d.allowedPercent()));
        m.put("tolerance", d.tolerance());
        m.put("comparer", d.comparer());
        m.put("expected", image(r.expected(), d.expected()));
        m.put("actual", image(r.actual(), d.actual()));
        m.put("diff", embed(r.diff()));
        m.put("pixels", d.pixels());
        m.put("regions", boxes(d.regions()));
        m.put("regionsTotal", d.regions().total());
        m.put("maxPercent", d.allowedPercent());
        m.put("map", null);
        m.put("hint", null);
        PerceptualComparer.Thresholds thresholds = d.thresholds();
        if (thresholds != null) {
            m.put("map", Map.of("src", embed(thresholds.image()), "stepSum", thresholds.stepSum(), "antialiased", thresholds.antialiased()));
            double hint = PerceptualComparer.HINT_STEP / 1000.0;
            if (hint < d.tolerance() && thresholds.differingAtHint() > d.pixels()) {
                double total = thresholds.image().getWidth() * (double) thresholds.image().getHeight();
                m.put("hint", Map.of("tolerance", hint, "pixels", thresholds.differingAtHint(),
                        "percent", VisualEngine.percent(100 * thresholds.differingAtHint() / total)));
            }
        }
        m.put("baseline", baseline(r.baseline()));
        m.put("update", update(r.status()));
        m.put("message", r.message());
        m.put("recordedEnvironment", d.recordedEnvironment());
        m.put("currentEnvironment", d.currentEnvironment());
        return m;
    }

    private static Map<String, Object> image(Path file, ReportDetail.Size size) {
        if (file == null || size == null) return null;
        return Map.of("src", embed(file), "w", size.width(), "h", size.height());
    }

    private static List<Map<String, Object>> boxes(DiffRegions.Regions regions) {
        return regions.boxes().stream()
                .map(b -> Map.<String, Object>of("x", b.x(), "y", b.y(), "w", b.w(), "h", b.h(), "pixels", b.pixels())).toList();
    }

    private static String embed(BufferedImage image) {
        try {
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(image, "png", png);
            return dataUri(png.toByteArray());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String dataUri(byte[] png) {
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(png);
    }

    private static String embed(Path file) {
        if (file == null) return null;
        try {
            return dataUri(Files.readAllBytes(file));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Relative to the module, because the absolute path of a CI machine means nothing to the reader. */
    private static String baseline(Path baseline) {
        Path module = Path.of(System.getProperty("basedir", System.getProperty("user.dir"))).toAbsolutePath();
        Path absolute = baseline.toAbsolutePath();
        return (absolute.startsWith(module) ? module.relativize(absolute) : absolute).toString().replace('\\', '/');
    }

    private static String update(VisualResult.Status status) {
        return switch (status) {
            case MISMATCH, SIZE_MISMATCH -> "-Dkctf.visual.update=true";
            case MISSING_BASELINE -> "-Dkctf.visual.update=missing";
            default -> null;
        };
    }

    /** Just enough JSON for the values above; {@code <} is escaped so that no text can close the script element. */
    static String json(Object value) {
        StringBuilder out = new StringBuilder();
        json(out, value);
        return out.toString();
    }

    private static void json(StringBuilder out, Object value) {
        if (value == null || value instanceof Number || value instanceof Boolean) {
            out.append(value);
        } else if (value instanceof Map<?, ?> map) {
            char separator = '{';
            for (Map.Entry<?, ?> e : map.entrySet()) {
                out.append(separator);
                json(out, e.getKey().toString());
                out.append(':');
                json(out, e.getValue());
                separator = ',';
            }
            out.append(map.isEmpty() ? "{}" : "}");
        } else if (value instanceof List<?> list) {
            out.append('[');
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) out.append(',');
                json(out, list.get(i));
            }
            out.append(']');
        } else {
            out.append('"');
            for (char c : value.toString().toCharArray()) {
                if (c == '"' || c == '\\') out.append('\\').append(c);
                else if (c < 0x20 || c == '<') out.append(String.format("\\u%04x", (int) c));
                else out.append(c);
            }
            out.append('"');
        }
    }
}
