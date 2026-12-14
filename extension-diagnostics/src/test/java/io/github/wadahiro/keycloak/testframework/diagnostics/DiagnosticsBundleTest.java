package io.github.wadahiro.keycloak.testframework.diagnostics;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

class DiagnosticsBundleTest {
    @TempDir Path directory;

    @Test
    void aJsonDumpStaysValidJsonAndKeepsNumbers() throws Exception {
        Map<String, Object> realm = new LinkedHashMap<>();
        realm.put("accessTokenLifespan", 300);
        realm.put("registrationAllowed", true);
        realm.put("secret", "client-secret-value");
        realm.put("registrationAccessToken", "abc");
        realm.put("credentials", List.of(Map.of("type", "password", "value", "hunter2")));
        realm.put("attributes", Map.of("note", "Bearer abcdefghijklmnop was used"));

        DiagnosticsBundle bundle = new DiagnosticsBundle(directory, true);
        bundle.json("realm.json", realm);

        JsonNode read = new ObjectMapper().readTree(directory.resolve("realm.json").toFile());
        assertEquals(300, read.get("accessTokenLifespan").asInt(), "a number is not a secret");
        assertTrue(read.get("registrationAllowed").asBoolean());
        assertEquals("***", read.get("secret").asText());
        assertEquals("***", read.get("registrationAccessToken").asText());
        assertEquals("***", read.get("credentials").asText(), "credentials are dropped whole");
        assertFalse(Files.readString(directory.resolve("realm.json")).contains("abcdefghij"));
    }

    @Test
    void maskingCanBeSwitchedOff() throws Exception {
        DiagnosticsBundle bundle = new DiagnosticsBundle(directory, false);
        bundle.json("a.json", Map.of("secret", "visible"));
        bundle.text("b.txt", "password=visible");
        assertTrue(Files.readString(directory.resolve("a.json")).contains("visible"));
        assertTrue(Files.readString(directory.resolve("b.txt")).contains("visible"));
    }

    @Test
    void aSourceCannotWriteOutsideTheBundle() {
        DiagnosticsBundle bundle = new DiagnosticsBundle(directory, true);
        assertThrows(IllegalArgumentException.class, () -> bundle.text("../escape.txt", "x"));
    }
}
