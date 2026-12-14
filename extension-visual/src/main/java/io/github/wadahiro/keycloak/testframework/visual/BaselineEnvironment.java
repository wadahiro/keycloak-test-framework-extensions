package io.github.wadahiro.keycloak.testframework.visual;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * Describes the machine and browser a capture was made with, and the ones the baselines were recorded with.
 * {@code id} is an optional name for a pinned reference environment ({@code kctf.visual.environment}); it exists
 * because {@code os.name} is just "Linux" and cannot tell a reference image from any other Linux.
 */
record BaselineEnvironment(String id, String browser, String browserVersion, String os, String arch) {
    static BaselineEnvironment current(String browser, String browserVersion) {
        return new BaselineEnvironment("", browser, browserVersion, System.getProperty("os.name"), System.getProperty("os.arch"));
    }

    BaselineEnvironment withId(String id) {
        return new BaselineEnvironment(id == null ? "" : id, browser, browserVersion, os, arch);
    }

    String describe() {
        return (id.isEmpty() ? "" : id + ": ") + browser + " " + browserVersion + " on " + os + " (" + arch + ")";
    }

    /** True when baselines recorded in {@code this} are not comparable with a capture made in {@code other}. */
    boolean differsFrom(BaselineEnvironment other) {
        return hardDiffers(other) || !browser.equals(other.browser) || !browserVersion.equals(other.browserVersion);
    }

    /** Operating system, architecture or the named reference environment differs: only a deliberate force may re-record. */
    boolean hardDiffers(BaselineEnvironment other) {
        if (!id.isEmpty() || !other.id.isEmpty()) return !id.equals(other.id);
        return !os.equals(other.os) || !arch.equals(other.arch);
    }

    /** Deterministic content (sorted keys, no timestamp), so an unchanged environment never changes the file. */
    String content() {
        return "arch=" + arch + "\nbrowser=" + browser + "\nbrowserVersion=" + browserVersion
                + "\nid=" + id + "\nos=" + os + "\n";
    }

    void write(Path file) throws IOException {
        String content = content();
        if (Files.isRegularFile(file) && Files.readString(file, StandardCharsets.UTF_8).equals(content)) return;
        Files.createDirectories(file.getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    static BaselineEnvironment read(Path file) {
        if (!Files.isRegularFile(file)) return null;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(file)) {
            p.load(in);
        } catch (IOException e) {
            return null;
        }
        return new BaselineEnvironment(p.getProperty("id", ""), p.getProperty("browser", "?"),
                p.getProperty("browserVersion", "?"), p.getProperty("os", "?"), p.getProperty("arch", "?"));
    }
}
