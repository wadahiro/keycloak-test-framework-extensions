package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import org.keycloak.testframework.config.Config;

/**
 * The {@code kctf.diagnostics.*} settings. They are read through the Framework's {@link Config}, so system properties,
 * environment variables and {@code keycloak-test.properties} all work, whatever CI runs the tests.
 */
public final class DiagnosticsSettings {
    /** When a bundle is written. */
    public enum Mode { OFF, FAILED, ALWAYS }

    private final Mode mode;
    private final Path outputDir;
    private final int maxLogBytes;
    private final boolean realm;
    private final boolean realmAll;
    private final List<String> focusUsers, focusClients, focusGroups;
    private final boolean redact;
    private final boolean console;
    private final Duration timeout;

    private DiagnosticsSettings(Mode mode, Path outputDir, int maxLogBytes, boolean realm, boolean realmAll, List<String> focusUsers, List<String> focusClients, List<String> focusGroups, boolean redact, boolean console, Duration timeout) {
        this.mode = mode;
        this.outputDir = outputDir;
        this.maxLogBytes = maxLogBytes;
        this.realm = realm;
        this.realmAll = realmAll;
        this.focusUsers = focusUsers;
        this.focusClients = focusClients;
        this.focusGroups = focusGroups;
        this.redact = redact;
        this.console = console;
        this.timeout = timeout;
    }

    public Mode mode() { return mode; }
    /** The directory the bundles go to. Relative to the project, so every CI can collect it as an artifact. */
    public Path outputDir() { return outputDir; }
    /** The most bytes of a server log kept in a bundle (the end of the log is kept). */
    public int maxLogBytes() { return maxLogBytes; }
    /** Whether realms are dumped through the admin API. Off by default. */
    public boolean realm() { return realm; }
    /** Whether the realm dump covers everything instead of what the test is found to use. */
    public boolean realmAll() { return realmAll; }
    /** Usernames, client ids and group paths named in the settings, whose state is always dumped. */
    public List<String> focusUsers() { return focusUsers; }
    public List<String> focusClients() { return focusClients; }
    public List<String> focusGroups() { return focusGroups; }
    /** Whether tokens, secrets and passwords are masked. */
    public boolean redact() { return redact; }
    /** Whether a short report is also printed to the console. */
    public boolean console() { return console; }
    /** The time one source may take before it is abandoned; the server may be what is broken. */
    public Duration timeout() { return timeout; }

    static DiagnosticsSettings load() {
        return of(Config::get);
    }

    /** Reads every key through {@code source}; unit tests pass a map lookup. */
    static DiagnosticsSettings of(Source source) {
        String mode = string(source, "kctf.diagnostics", "failed").toLowerCase(Locale.ROOT);
        Mode parsed = switch (mode) {
            case "off", "false" -> Mode.OFF;
            case "failed", "on-failure", "only-on-failure", "true" -> Mode.FAILED;
            case "always", "on" -> Mode.ALWAYS;
            default -> throw invalid("kctf.diagnostics", mode, "off, failed or always");
        };
        return new DiagnosticsSettings(
                parsed,
                Path.of(string(source, "kctf.diagnostics.output.dir", "target/kctf-diagnostics")),
                integer(source, "kctf.diagnostics.log.maxBytes", 2 * 1024 * 1024),
                bool(source, "kctf.diagnostics.realm", false),
                scope(source),
                list(string(source, "kctf.diagnostics.realm.users", "")),
                list(string(source, "kctf.diagnostics.realm.clients", "")),
                list(string(source, "kctf.diagnostics.realm.groups", "")),
                bool(source, "kctf.diagnostics.redact", true),
                bool(source, "kctf.diagnostics.console", true),
                Duration.ofMillis(integer(source, "kctf.diagnostics.timeout", 10_000)));
    }

    /** A lookup of one key with a default, shaped like {@link Config#get(String, Object, Class)}. */
    interface Source {
        <T> T get(String key, T defaultValue, Class<T> type);
    }

    private static String string(Source source, String key, String defaultValue) {
        String value = source.get(key, defaultValue, String.class);
        return value == null ? defaultValue : value.trim();
    }

    private static boolean scope(Source source) {
        String scope = string(source, "kctf.diagnostics.realm.scope", "related").toLowerCase(Locale.ROOT);
        if (scope.equals("related")) return false;
        if (scope.equals("all")) return true;
        throw invalid("kctf.diagnostics.realm.scope", scope, "related or all");
    }

    private static List<String> list(String value) {
        return value.isBlank() ? List.of() : Arrays.stream(value.split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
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
            throw invalid(key, value, "a non-negative integer");
        }
    }

    private static IllegalArgumentException invalid(String key, String value, String expected) {
        return new IllegalArgumentException("Invalid " + key + "=" + value + "; expected " + expected);
    }
}
