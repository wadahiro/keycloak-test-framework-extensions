package io.github.wadahiro.keycloak.testframework.diagnostics;

/** Records what a test left in {@link ExtensionProbes#state} at the moment the evidence was taken. */
public final class ProbeSource implements DiagnosticsSource {
    @Override public String id() { return "probe"; }

    @Override
    public void collect(DiagnosticsContext context, Object begun, DiagnosticsBundle bundle) {
        if (ExtensionProbes.state != null) bundle.text("probe.txt", ExtensionProbes.state);
    }
}
