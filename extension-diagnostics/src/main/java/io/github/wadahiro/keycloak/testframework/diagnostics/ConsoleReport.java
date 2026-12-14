package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.io.PrintStream;
import java.time.Instant;

/**
 * Prints a short report of a failed test to the console. Where the CI can fold log sections, the report is one: GitLab CI
 * and GitHub Actions are told apart by the variables each of them sets; anywhere else it is plain text.
 */
final class ConsoleReport {
    private ConsoleReport() {}

    static void print(PrintStream out, java.util.Map<String, String> environment, Summary summary, java.nio.file.Path directory, String logTail) {
        String title = "Keycloak test diagnostics: " + summary.test() + " " + summary.outcome();
        String id = "kctf_" + FileNames.sanitize(summary.className() + "_" + summary.method());
        long now = Instant.now().getEpochSecond();
        boolean gitlab = environment.containsKey("GITLAB_CI");
        boolean github = "true".equals(environment.get("GITHUB_ACTIONS"));
        if (gitlab) out.print("\u001b[0Ksection_start:" + now + ":" + id + "[collapsed=true]\r\u001b[0K" + title + "\n");
        else if (github) out.println("::group::" + title);
        else out.println("---- " + title + " ----");
        if (summary.exception() != null) out.println(summary.exception() + (summary.message() == null ? "" : ": " + summary.message()));
        out.println("Files: " + directory + " (" + summary.files().size() + ")");
        summary.notes().forEach(note -> out.println("Note: " + note));
        if (logTail != null && !logTail.isBlank()) {
            out.println("-- end of the server log --");
            out.println(logTail);
        }
        if (gitlab) out.print("\u001b[0Ksection_end:" + now + ":" + id + "\r\u001b[0K\n");
        else if (github) out.println("::endgroup::");
        else out.println("---- end of Keycloak test diagnostics ----");
        out.flush();
    }

    /** The last {@code lines} lines of a text. */
    static String lastLines(String text, int lines) {
        if (text == null) return "";
        String[] all = text.split("\n");
        int from = Math.max(0, all.length - lines);
        return String.join("\n", java.util.Arrays.copyOfRange(all, from, all.length));
    }
}
