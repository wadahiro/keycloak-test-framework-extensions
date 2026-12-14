package io.github.wadahiro.keycloak.testframework.playwright;

import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Naming of the per-test artefact directory and the decision which artefacts to keep. */
final class FailureArtifacts {
    private static final Pattern INVOCATION = Pattern.compile("\\[(?:test-template-invocation|test-factory-invocation):#(\\d+)\\]");
    private static final Pattern UNSAFE = Pattern.compile("[^A-Za-z0-9._-]");

    private FailureArtifacts() {}

    enum Outcome { PASSED, FAILED, ABORTED }

    /**
     * {@code <output>/<TestClass>/<method>[-<invocation>]}. Names are reduced to {@code [A-Za-z0-9._-]} so that a
     * display name or a parameter can never escape the output directory.
     */
    static Path directory(Path output, String className, String methodName, String uniqueId) {
        String simple = className.substring(className.lastIndexOf('.') + 1).replace('$', '.');
        String method = sanitize(methodName);
        Matcher invocation = INVOCATION.matcher(uniqueId == null ? "" : uniqueId);
        String last = null;
        while (invocation.find()) last = invocation.group(1);
        return output.resolve(sanitize(simple)).resolve(last == null ? method : method + "-" + last);
    }

    static String sanitize(String name) {
        String cleaned = UNSAFE.matcher(name).replaceAll("_");
        return cleaned.isEmpty() || cleaned.equals(".") || cleaned.equals("..") ? "_" : cleaned;
    }

    /** Trace and screenshots are kept for a failed test only (unless the mode is {@code on}). */
    static boolean keep(PlaywrightSettings.Mode mode, Outcome outcome) {
        return mode.keep(outcome == Outcome.FAILED);
    }
}
