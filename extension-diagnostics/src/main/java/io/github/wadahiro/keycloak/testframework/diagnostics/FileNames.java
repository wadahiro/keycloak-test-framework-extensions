package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Names a test's directory. It follows the Playwright extension's naming, so both write the same {@code <Class>/<method>}. */
final class FileNames {
    private static final Pattern INVOCATION = Pattern.compile("\\[(?:test-template-invocation|test-factory-invocation):#(\\d+)\\]");
    private static final Pattern UNSAFE = Pattern.compile("[^A-Za-z0-9._-]");

    private FileNames() {}

    /** {@code <root>/<TestClass>/<method>[-<invocation>]}; a display name can never escape the root. */
    static Path testDirectory(Path root, String className, String methodName, String uniqueId) {
        String simple = className.substring(className.lastIndexOf('.') + 1).replace('$', '.');
        Matcher invocation = INVOCATION.matcher(uniqueId == null ? "" : uniqueId);
        String last = null;
        while (invocation.find()) last = invocation.group(1);
        String method = sanitize(methodName);
        return root.resolve(sanitize(simple)).resolve(last == null ? method : method + "-" + last);
    }

    static String sanitize(String name) {
        String cleaned = UNSAFE.matcher(name).replaceAll("_");
        return cleaned.isEmpty() || cleaned.equals(".") || cleaned.equals("..") ? "_" : cleaned;
    }
}
