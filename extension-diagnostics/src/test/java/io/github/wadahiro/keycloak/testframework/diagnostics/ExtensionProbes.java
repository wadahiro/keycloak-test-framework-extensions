package io.github.wadahiro.keycloak.testframework.diagnostics;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Test classes that {@link DiagnosticsExtensionTest} runs through the JUnit Launcher; they are inert in a normal run. */
final class ExtensionProbes {
    static volatile String state;

    private ExtensionProbes() {}

    @KeycloakDiagnostics
    @EnabledIfSystemProperty(named = "kctf.diagnostics.probe", matches = "true")
    static class Failing {
        @Test void fails() {
            state = "state-at-failure";
            throw new AssertionError("boom client_secret=hunter2hunter2");
        }
        @Test void passes() { state = "passed"; }
        @AfterEach void cleanup() { state = "cleaned-up"; }
    }

    @KeycloakDiagnostics
    @EnabledIfSystemProperty(named = "kctf.diagnostics.probe", matches = "true")
    static class FailingSetup {
        @BeforeEach void setUp() { state = null; throw new IllegalStateException("setup broke"); }
        @Test void neverRuns() {}
    }
}
