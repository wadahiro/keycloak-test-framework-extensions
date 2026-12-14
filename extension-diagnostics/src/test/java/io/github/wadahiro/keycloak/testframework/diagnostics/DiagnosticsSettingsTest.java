package io.github.wadahiro.keycloak.testframework.diagnostics;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;

class DiagnosticsSettingsTest {
    private static DiagnosticsSettings settings(Map<String, String> values) {
        return DiagnosticsSettings.of(new DiagnosticsSettings.Source() {
            @Override
            @SuppressWarnings("unchecked")
            public <T> T get(String key, T defaultValue, Class<T> type) {
                return (T) values.getOrDefault(key, (String) defaultValue);
            }
        });
    }

    @Test
    void defaultsAreProjectRelativeAndSafe() {
        DiagnosticsSettings s = settings(Map.of());
        assertEquals(DiagnosticsSettings.Mode.FAILED, s.mode());
        assertEquals(Path.of("target/kctf-diagnostics"), s.outputDir());
        assertFalse(s.realm(), "the realm dump is opt-in");
        assertTrue(s.redact());
    }

    @Test
    void theRealmDumpIsNarrowedUnlessAskedForEverything() {
        DiagnosticsSettings s = settings(Map.of());
        assertFalse(s.realmAll());
        assertTrue(s.focusUsers().isEmpty());
        DiagnosticsSettings named = settings(Map.of("kctf.diagnostics.realm.scope", "all",
                "kctf.diagnostics.realm.users", "alice, bob", "kctf.diagnostics.realm.groups", "/staff"));
        assertTrue(named.realmAll());
        assertEquals(java.util.List.of("alice", "bob"), named.focusUsers());
        assertEquals(java.util.List.of("/staff"), named.focusGroups());
        assertThrows(IllegalArgumentException.class, () -> settings(Map.of("kctf.diagnostics.realm.scope", "some")));
    }

    @Test
    void modesAndValidation() {
        assertEquals(DiagnosticsSettings.Mode.ALWAYS, settings(Map.of("kctf.diagnostics", "always")).mode());
        assertEquals(DiagnosticsSettings.Mode.OFF, settings(Map.of("kctf.diagnostics", "off")).mode());
        assertThrows(IllegalArgumentException.class, () -> settings(Map.of("kctf.diagnostics", "sometimes")));
        assertThrows(IllegalArgumentException.class, () -> settings(Map.of("kctf.diagnostics.timeout", "-1")));
    }
}
