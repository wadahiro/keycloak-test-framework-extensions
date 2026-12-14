package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.util.List;
import java.util.Map;

/** What the summary page and {@code summary.json} say about one test. */
record Summary(String test, String className, String method, String outcome, String time, String exception,
        String message, Map<String, Long> files, List<String> notes, Map<String, String> sourceStatus) {
}
