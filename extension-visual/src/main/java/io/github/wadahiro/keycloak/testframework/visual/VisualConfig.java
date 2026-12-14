package io.github.wadahiro.keycloak.testframework.visual;

import java.nio.file.Path;
import java.util.Locale;

import org.keycloak.testframework.config.Config;

/** The {@code kctf.visual.*} settings, read through the Framework's configuration. */
final class VisualConfig {
    enum Update { OFF, MISSING, ALL }

    /** What to do when the baselines were recorded in another environment than this run. */
    enum Mismatch { AUTO, SKIP, FAIL, COMPARE }

    final boolean enabled;
    final Update update;
    final Path baselineDir;
    final Path outputDir;
    final String runtime;
    final int timeoutMillis;
    final double pixelTolerance;
    final double maxDifferentPercent;
    final String environment;
    final Mismatch mismatch;
    final boolean forceUpdate;

    VisualConfig(boolean enabled, Update update, Path baselineDir, Path outputDir, String runtime, int timeoutMillis,
            double pixelTolerance, double maxDifferentPercent, String environment, Mismatch mismatch, boolean forceUpdate) {
        this.enabled = enabled;
        this.update = update;
        this.baselineDir = baselineDir;
        this.outputDir = outputDir;
        this.runtime = runtime;
        this.timeoutMillis = timeoutMillis;
        this.pixelTolerance = pixelTolerance;
        this.maxDifferentPercent = maxDifferentPercent;
        this.environment = environment;
        this.mismatch = mismatch;
        this.forceUpdate = forceUpdate;
    }

    static VisualConfig load() {
        return new VisualConfig(
                bool("kctf.visual.enabled", true),
                update(str("kctf.visual.update", "false")),
                resolve(str("kctf.visual.baseline.dir", "src/test/resources/visual")),
                resolve(str("kctf.visual.output.dir", "target/visual")),
                str("kctf.visual.runtime", ""),
                (int) number("kctf.visual.timeout", 10_000),
                number("kctf.visual.pixelTolerance", 0.1),
                number("kctf.visual.maxDifferentPercent", 0.0),
                str("kctf.visual.environment", ""),
                mismatch(str("kctf.visual.environment.mismatch", "auto")),
                bool("kctf.visual.update.force", false));
    }

    private static String str(String key, String def) {
        String v = Config.get(key, def, String.class);
        return v == null ? def : v.trim();
    }

    private static boolean bool(String key, boolean def) {
        String v = str(key, Boolean.toString(def)).toLowerCase(Locale.ROOT);
        if (v.equals("true")) return true;
        if (v.equals("false")) return false;
        throw new IllegalArgumentException("Invalid value '" + v + "' for " + key + ": expected true or false");
    }

    private static double number(String key, double def) {
        String v = str(key, Double.toString(def));
        try {
            double d = Double.parseDouble(v);
            if (d < 0) throw new NumberFormatException();
            return d;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Invalid value '" + v + "' for " + key + ": expected a non-negative number");
        }
    }

    static Update update(String v) {
        switch (v.toLowerCase(Locale.ROOT)) {
            case "false": return Update.OFF;
            case "missing": return Update.MISSING;
            case "true": return Update.ALL;
            default: throw new IllegalArgumentException("Invalid value '" + v + "' for kctf.visual.update: expected false, missing or true");
        }
    }

    static Mismatch mismatch(String v) {
        switch (v.toLowerCase(Locale.ROOT)) {
            case "auto": return Mismatch.AUTO;
            case "skip": return Mismatch.SKIP;
            case "fail": return Mismatch.FAIL;
            case "compare": return Mismatch.COMPARE;
            default: throw new IllegalArgumentException("Invalid value '" + v + "' for kctf.visual.environment.mismatch: expected auto, skip, fail or compare");
        }
    }

    /** {@code auto} fails on CI (a skipped check there would hide a moved baseline) and skips elsewhere. */
    Mismatch effectiveMismatch() {
        if (mismatch != Mismatch.AUTO) return mismatch;
        String ci = System.getenv("CI");
        return ci != null && !ci.isEmpty() && !ci.equalsIgnoreCase("false") ? Mismatch.FAIL : Mismatch.SKIP;
    }

    private static Path resolve(String value) {
        Path p = Path.of(value);
        if (p.isAbsolute()) return p;
        String basedir = System.getProperty("basedir");
        return (basedir != null ? Path.of(basedir) : Path.of(System.getProperty("user.dir"))).resolve(p);
    }
}
