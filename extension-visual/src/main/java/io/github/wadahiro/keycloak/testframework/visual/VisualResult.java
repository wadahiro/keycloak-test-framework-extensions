package io.github.wadahiro.keycloak.testframework.visual;

import java.nio.file.Path;

/** Outcome of one comparison. Paths are absolute. */
public final class VisualResult {
    public enum Status {
        /** Within the policy. */
        MATCH,
        /** Same size, too many differing pixels. */
        MISMATCH,
        /** Width or height differs; never tolerated, reported as 100 %. */
        SIZE_MISMATCH,
        /** No baseline file and update mode is off. */
        MISSING_BASELINE,
        /** Update mode wrote or replaced the baseline. */
        BASELINE_WRITTEN,
        /** The baselines were recorded in another environment and {@code kctf.visual.environment.mismatch} is fail. */
        ENVIRONMENT_MISMATCH,
        /** {@code kctf.visual.enabled=false} or an environment mismatch that is skipped: captured, not compared. */
        SKIPPED
    }

    private final String name;
    private final Status status;
    private final double differentPercent;
    private final Path baseline, actual, expected, diff;
    private final String message;

    VisualResult(String name, Status status, double differentPercent, Path baseline, Path actual, Path expected, Path diff, String message) {
        this.name = name;
        this.status = status;
        this.differentPercent = differentPercent;
        this.baseline = baseline;
        this.actual = actual;
        this.expected = expected;
        this.diff = diff;
        this.message = message;
    }

    public String name() { return name; }

    public Status status() { return status; }

    /** True for MATCH, BASELINE_WRITTEN and SKIPPED. */
    public boolean passed() {
        return status == Status.MATCH || status == Status.BASELINE_WRITTEN || status == Status.SKIPPED;
    }

    /** Percentage (0 to 100) of pixels that differ beyond the tolerance; 100 for SIZE_MISMATCH; 0 when not compared. */
    public double differentPercent() { return differentPercent; }

    /** The baseline file in the test sources (it may not exist). */
    public Path baseline() { return baseline; }

    /** The captured image under the output directory; written for every status except MATCH. */
    public Path actual() { return actual; }

    /** Copy of the baseline under the output directory; null unless MISMATCH or SIZE_MISMATCH. */
    public Path expected() { return expected; }

    /** The differing pixels marked in red; null unless MISMATCH or SIZE_MISMATCH. */
    public Path diff() { return diff; }

    /** The text {@code assertMatches} uses as its AssertionError message; empty when {@link #passed()}. */
    public String message() { return message; }

    @Override
    public String toString() { return name + ": " + status + (message.isEmpty() ? "" : "\n" + message); }
}
