package io.github.wadahiro.keycloak.testframework.visual;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds text that looks like an unresolved message key. Pure string logic, usable for mail bodies too. */
public final class MessageKeys {
    private static final Pattern REFERENCE = Pattern.compile("\\$\\{[^}\\s]+}");
    private static final Pattern MARKED = Pattern.compile("\\?\\?\\?[^?\\s][^?]*\\?\\?\\?");
    private static final Pattern BARE = Pattern.compile("^[a-z]+[A-Z][A-Za-z0-9]*$");

    private MessageKeys() {}

    /**
     * Returns the suspicious fragments of {@code text}, examined line by line: {@code ${key}} references,
     * {@code ???key???} markers, and a whole line that is one camelCase identifier such as {@code doLogIn}
     * (Keycloak prints the key itself when no bundle defines it).
     */
    public static List<String> findIn(String text) {
        List<String> found = new ArrayList<>();
        if (text == null) return found;
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) continue;
            Matcher ref = REFERENCE.matcher(trimmed);
            while (ref.find()) found.add(ref.group());
            Matcher marked = MARKED.matcher(trimmed);
            while (marked.find()) found.add(marked.group());
            if (BARE.matcher(trimmed).matches()) found.add(trimmed);
        }
        return found;
    }

    /** Same, without the fragments equal to one of {@code allowed}. */
    public static List<String> findIn(String text, String... allowed) {
        List<String> found = findIn(text);
        found.removeAll(Arrays.asList(allowed));
        return found;
    }
}
