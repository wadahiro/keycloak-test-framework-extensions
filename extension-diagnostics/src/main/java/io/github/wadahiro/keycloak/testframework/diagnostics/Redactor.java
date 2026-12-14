package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Masks tokens, secrets and passwords in text that is about to be written to a diagnostics bundle. */
final class Redactor {
    private static final String MASK = "***";
    private static final Pattern BEARER = Pattern.compile("(?i)\\b(Bearer|Basic)\\s+[A-Za-z0-9._~+/=-]{8,}");
    private static final Pattern JWT = Pattern.compile("eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]*");
    /**
     * key=value, key: value and "key":"value" (also with the quotes escaped, as in a JSON string inside a log line),
     * where the key names a secret. Group 1 is everything up to the value, group 2 the value.
     */
    private static final Pattern KEYED = Pattern.compile(
            "(?i)(([\"']|\\\\\")?[A-Za-z0-9_.-]*(?:password|passwd|secret|token|authorization|credential|api[_-]?key|client_assertion|\\bcode\\b)[A-Za-z0-9_.-]*([\"']|\\\\\")?\\s*(?:::|[:=])\\s*)"
                    + "(\\\\\"[^\"\\\\]*\\\\\"|\"[^\"]*\"|'[^']*'|[^\\s,;&}\\]\"']+)");
    private static final Pattern SECRET_KEY = Pattern.compile("(?i).*(password|passwd|secret|token|credential|authorization|api[_-]?key).*");

    private Redactor() {}

    static String redact(String text) {
        if (text == null || text.isEmpty()) return text;
        String masked = BEARER.matcher(text).replaceAll("$1 " + MASK);
        masked = JWT.matcher(masked).replaceAll(MASK);
        Matcher keyed = KEYED.matcher(masked);
        StringBuilder out = new StringBuilder();
        while (keyed.find()) {
            String value = keyed.group(4);
            String replacement;
            if (value.startsWith("\\\"")) replacement = "\\\"" + MASK + "\\\"";
            else if (value.startsWith("\"")) replacement = "\"" + MASK + "\"";
            else if (value.startsWith("'")) replacement = "'" + MASK + "'";
            else replacement = MASK;
            keyed.appendReplacement(out, Matcher.quoteReplacement(keyed.group(1) + replacement));
        }
        keyed.appendTail(out);
        return out.toString();
    }

    /** Whether a JSON field holds a secret, so its whole value is dropped. */
    static boolean secretKey(String name) {
        return SECRET_KEY.matcher(name).matches();
    }

    static String mask() { return MASK; }
}
