package io.github.wadahiro.keycloak.testframework.diagnostics;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.platform.engine.discovery.DiscoverySelectors.selectClass;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;

class DiagnosticsExtensionTest {
    @TempDir Path output;

    @BeforeEach
    void configure() {
        System.setProperty("kctf.diagnostics.probe", "true");
        System.setProperty("kctf.diagnostics.output.dir", output.toString());
        System.setProperty("kctf.diagnostics.console", "false");
    }

    @AfterEach
    void reset() {
        for (String key : new String[] {"kctf.diagnostics.probe", "kctf.diagnostics.output.dir", "kctf.diagnostics.console", "kctf.diagnostics"}) System.clearProperty(key);
        ExtensionProbes.state = null;
    }

    private void run(Class<?> type) {
        var request = LauncherDiscoveryRequestBuilder.request().selectors(selectClass(type)).build();
        LauncherFactory.create().execute(request);
    }

    @Test
    void aFailedTestLeavesItsEvidenceTakenBeforeItsCleanupRan() throws Exception {
        run(ExtensionProbes.Failing.class);
        Path bundle = output.resolve("ExtensionProbes.Failing").resolve("fails");
        assertTrue(Files.isRegularFile(bundle.resolve("index.html")));
        assertTrue(Files.isRegularFile(bundle.resolve("summary.json")));
        assertEquals("state-at-failure", Files.readString(bundle.resolve("probe.txt")),
                "the evidence must be taken before @AfterEach runs");
        String failure = Files.readString(bundle.resolve("failure.txt"));
        assertTrue(failure.contains("boom"));
        assertFalse(failure.contains("hunter2hunter2"), "secrets are masked");
        assertTrue(Files.readString(output.resolve("index.html")).contains("ExtensionProbes.Failing/fails/index.html"));
    }

    @Test
    void aPassingTestLeavesNothing() {
        run(ExtensionProbes.Failing.class);
        assertFalse(Files.exists(output.resolve("ExtensionProbes.Failing").resolve("passes")));
    }

    @Test
    void aFailureBeforeTheTestMethodStillGetsASummary() throws Exception {
        run(ExtensionProbes.FailingSetup.class);
        Path bundle = output.resolve("ExtensionProbes.FailingSetup").resolve("neverRuns");
        assertTrue(Files.isRegularFile(bundle.resolve("index.html")));
        assertFalse(Files.exists(bundle.resolve("probe.txt")), "only sources that need no test resources run");
        assertTrue(Files.readString(bundle.resolve("summary.json")).contains("before its method ran"));
    }

    @Test
    void alwaysModeAlsoWritesPassingTests() {
        System.setProperty("kctf.diagnostics", "always");
        run(ExtensionProbes.Failing.class);
        assertTrue(Files.exists(output.resolve("ExtensionProbes.Failing").resolve("passes").resolve("index.html")));
    }

    @Test
    void browserArtifactsOfTheSameTestAreLinkedFromItsSummary() throws Exception {
        Path playwright = output.resolve("pw");
        Path theirs = playwright.resolve("ExtensionProbes.Failing").resolve("fails");
        Files.createDirectories(theirs);
        Files.writeString(theirs.resolve("trace.zip"), "x");
        System.setProperty("kctf.playwright.output.dir", playwright.toString());
        try {
            run(ExtensionProbes.Failing.class);
        } finally {
            System.clearProperty("kctf.playwright.output.dir");
        }
        String page = Files.readString(output.resolve("ExtensionProbes.Failing").resolve("fails").resolve("index.html"));
        assertTrue(page.contains("fails/trace.zip"), page);
        assertTrue(page.contains("../../pw/ExtensionProbes.Failing/fails/trace.zip"), "a relative link: " + page);
    }

    @Test
    void offModeWritesNothing() {
        System.setProperty("kctf.diagnostics", "off");
        run(ExtensionProbes.Failing.class);
        assertFalse(Files.exists(output.resolve("ExtensionProbes.Failing")));
    }
}
