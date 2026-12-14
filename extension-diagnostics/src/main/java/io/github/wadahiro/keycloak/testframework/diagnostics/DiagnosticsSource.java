package io.github.wadahiro.keycloak.testframework.diagnostics;

/**
 * One kind of evidence in a bundle: the server log, the mail inbox, a realm dump. Extensions add their own by
 * listing an implementation in {@code META-INF/services/io.github.wadahiro.keycloak.testframework.diagnostics.DiagnosticsSource}.
 * A source must not depend on anything the test does not already have on its class path.
 */
public interface DiagnosticsSource {
    /** A short name for the bundle's summary, such as {@code server-log}. */
    String id();

    /** Called before each test; what it returns is handed back to {@link #collect}, so a source can mark where its data starts. */
    default Object begin(DiagnosticsContext context) throws Exception {
        return null;
    }

    /**
     * Writes this source's evidence. It runs right after the test method, before the test's own cleanup and before a
     * snapshot restore, so it sees the state the test failed in. An exception here is recorded in the summary and never
     * replaces the test's own failure.
     */
    void collect(DiagnosticsContext context, Object begun, DiagnosticsBundle bundle) throws Exception;

    /**
     * Whether this source also runs when the test failed before its method started (a failing {@code @BeforeEach}
     * or setup). Only sources that need no live test resources should say yes.
     */
    default boolean runsWithoutTestResources() {
        return false;
    }
}
