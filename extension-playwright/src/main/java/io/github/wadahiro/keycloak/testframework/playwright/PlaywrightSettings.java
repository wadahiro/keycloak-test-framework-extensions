package io.github.wadahiro.keycloak.testframework.playwright;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.keycloak.testframework.config.Config;

/**
 * The {@code kctf.playwright.*} settings. They are read through the Framework's {@link Config}, so system properties,
 * environment variables and {@code keycloak-test.properties} all work.
 */
final class PlaywrightSettings {
    /** When an artefact is kept. */
    enum Mode {
        OFF, ON, ONLY_ON_FAILURE;

        boolean keep(boolean failed) {
            return this == ON || (this == ONLY_ON_FAILURE && failed);
        }
    }

    final String browser;
    final String channel;
    final boolean headless;
    final int slowMo;
    final List<String> args;
    final String locale;
    final String timezone;
    final int viewportWidth;
    final int viewportHeight;
    final boolean ignoreHttpsErrors;
    final int timeoutMillis;
    final Mode trace;
    final Mode screenshot;
    final Mode video;
    final Path outputDir;

    private PlaywrightSettings(String browser, String channel, boolean headless, int slowMo, List<String> args,
            String locale, String timezone, int viewportWidth, int viewportHeight, boolean ignoreHttpsErrors,
            int timeoutMillis, Mode trace, Mode screenshot, Mode video, Path outputDir) {
        this.browser = browser;
        this.channel = channel;
        this.headless = headless;
        this.slowMo = slowMo;
        this.args = args;
        this.locale = locale;
        this.timezone = timezone;
        this.viewportWidth = viewportWidth;
        this.viewportHeight = viewportHeight;
        this.ignoreHttpsErrors = ignoreHttpsErrors;
        this.timeoutMillis = timeoutMillis;
        this.trace = trace;
        this.screenshot = screenshot;
        this.video = video;
        this.outputDir = outputDir;
    }

    static PlaywrightSettings load() {
        return of(Config::get);
    }

    /** Reads every key through {@code source}; unit tests pass a map lookup. */
    static PlaywrightSettings of(Source source) {
        String browser = string(source, "kctf.playwright.browser", "chromium").toLowerCase(Locale.ROOT);
        if (!List.of("chromium", "firefox", "webkit").contains(browser)) {
            throw invalid("kctf.playwright.browser", browser, "chromium, firefox or webkit");
        }
        int[] viewport = viewport(string(source, "kctf.playwright.viewport", "1280x800"));
        return new PlaywrightSettings(
                browser,
                string(source, "kctf.playwright.channel", ""),
                bool(source, "kctf.playwright.headless", true),
                integer(source, "kctf.playwright.slowMo", 0),
                list(string(source, "kctf.playwright.args", "")),
                string(source, "kctf.playwright.locale", "en-US"),
                string(source, "kctf.playwright.timezone", "UTC"),
                viewport[0], viewport[1],
                bool(source, "kctf.playwright.ignoreHttpsErrors", true),
                integer(source, "kctf.playwright.timeout", 10_000),
                mode(source, "kctf.playwright.trace", "retain-on-failure"),
                mode(source, "kctf.playwright.screenshot", "only-on-failure"),
                mode(source, "kctf.playwright.video", "off"),
                outputDir(string(source, "kctf.playwright.output.dir", "target/playwright")));
    }

    /** A lookup of one key with a default, shaped like {@link Config#get(String, Object, Class)}. */
    interface Source {
        <T> T get(String key, T defaultValue, Class<T> type);
    }

    private static String string(Source source, String key, String defaultValue) {
        String value = source.get(key, defaultValue, String.class);
        return value == null ? defaultValue : value.trim();
    }

    private static boolean bool(Source source, String key, boolean defaultValue) {
        String value = string(source, key, Boolean.toString(defaultValue)).toLowerCase(Locale.ROOT);
        if (value.equals("true")) return true;
        if (value.equals("false")) return false;
        throw invalid(key, value, "true or false");
    }

    private static int integer(Source source, String key, int defaultValue) {
        String value = string(source, key, Integer.toString(defaultValue));
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 0) throw new NumberFormatException();
            return parsed;
        } catch (NumberFormatException e) {
            throw invalid(key, value, "a non-negative whole number");
        }
    }

    private static Mode mode(Source source, String key, String defaultValue) {
        String value = string(source, key, defaultValue).toLowerCase(Locale.ROOT);
        switch (value) {
            case "off": return Mode.OFF;
            case "on": return Mode.ON;
            case "retain-on-failure":
            case "only-on-failure": return Mode.ONLY_ON_FAILURE;
            default: throw invalid(key, value, "off, on, or retain-on-failure (only-on-failure for screenshots)");
        }
    }

    private static int[] viewport(String value) {
        String[] parts = value.toLowerCase(Locale.ROOT).split("x");
        try {
            if (parts.length == 2) {
                int w = Integer.parseInt(parts[0].trim());
                int h = Integer.parseInt(parts[1].trim());
                if (w > 0 && h > 0) return new int[] {w, h};
            }
        } catch (NumberFormatException ignored) {
            // reported below
        }
        throw invalid("kctf.playwright.viewport", value, "<width>x<height>, for example 1280x800");
    }

    private static List<String> list(String value) {
        if (value.isBlank()) return List.of();
        return Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }

    private static Path outputDir(String value) {
        Path path = Path.of(value);
        if (path.isAbsolute()) return path;
        String basedir = System.getProperty("basedir");
        return (basedir != null ? Path.of(basedir) : Path.of(System.getProperty("user.dir"))).resolve(path);
    }

    private static IllegalArgumentException invalid(String key, String value, String expected) {
        return new IllegalArgumentException("Invalid value '" + value + "' for " + key + ": expected " + expected);
    }
}
