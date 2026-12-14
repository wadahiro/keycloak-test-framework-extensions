package io.github.wadahiro.keycloak.testframework.playwright;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;

class PlaywrightUnitTest {
    private static PlaywrightSettings settings(Map<String, String> values) {
        return PlaywrightSettings.of(new PlaywrightSettings.Source() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> T get(String key, T defaultValue, Class<T> type) {
                return (T) values.getOrDefault(key, (String) defaultValue);
            }
        });
    }

    @Test
    void defaults() {
        PlaywrightSettings s = settings(Map.of());
        assertEquals("chromium", s.browser);
        assertTrue(s.headless);
        assertEquals(1280, s.viewportWidth);
        assertEquals(800, s.viewportHeight);
        assertEquals(10_000, s.timeoutMillis);
        assertEquals(PlaywrightSettings.Mode.ONLY_ON_FAILURE, s.trace);
        assertTrue(s.outputDir.isAbsolute());
    }

    @Test
    void overridesAndInvalidValuesNameTheKey() {
        PlaywrightSettings s = settings(Map.of("kctf.playwright.viewport", "800x600", "kctf.playwright.args", "--a, --b"));
        assertEquals(600, s.viewportHeight);
        assertEquals(2, s.args.size());
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> settings(Map.of("kctf.playwright.timeout", "abc")));
        assertTrue(e.getMessage().contains("kctf.playwright.timeout"));
        assertThrows(IllegalArgumentException.class, () -> settings(Map.of("kctf.playwright.browser", "ie")));
        assertThrows(IllegalArgumentException.class, () -> settings(Map.of("kctf.playwright.trace", "sometimes")));
    }

    @Test
    void videoIsOffByDefaultAndRetainsOnFailureWhenAsked() {
        assertEquals(PlaywrightSettings.Mode.OFF, settings(Map.of()).video);
        assertEquals(PlaywrightSettings.Mode.ONLY_ON_FAILURE,
                settings(Map.of("kctf.playwright.video", "retain-on-failure")).video);
    }

    @Test
    void directoryNamesAreSafe() {
        Path out = Path.of("/out");
        assertEquals(Path.of("/out/MyIT/login"), FailureArtifacts.directory(out, "a.b.MyIT", "login", null));
        assertEquals(Path.of("/out/MyIT.Inner/p-2"),
                FailureArtifacts.directory(out, "a.b.MyIT$Inner", "p", "[engine:x]/[test-template:p]/[test-template-invocation:#2]"));
        assertEquals(Path.of("/out/MyIT/______"), FailureArtifacts.directory(out, "MyIT", "../../x/y", null).getParent().resolve("______"));
        assertTrue(FailureArtifacts.directory(out, "MyIT", "../..", null).startsWith(out));
    }

    @Test
    void keepDecisions() {
        assertTrue(FailureArtifacts.keep(PlaywrightSettings.Mode.ONLY_ON_FAILURE, FailureArtifacts.Outcome.FAILED));
        assertFalse(FailureArtifacts.keep(PlaywrightSettings.Mode.ONLY_ON_FAILURE, FailureArtifacts.Outcome.PASSED));
        assertFalse(FailureArtifacts.keep(PlaywrightSettings.Mode.ONLY_ON_FAILURE, FailureArtifacts.Outcome.ABORTED));
        assertTrue(FailureArtifacts.keep(PlaywrightSettings.Mode.ON, FailureArtifacts.Outcome.PASSED));
        assertFalse(FailureArtifacts.keep(PlaywrightSettings.Mode.OFF, FailureArtifacts.Outcome.FAILED));
    }
}
