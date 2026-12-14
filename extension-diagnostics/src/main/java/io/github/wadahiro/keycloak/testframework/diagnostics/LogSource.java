package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * The Keycloak log of one test. A Keycloak that runs in a child process writes a log file whose path the runtime
 * adapter publishes as {@value #SERVER_LOG_PROPERTY}; the part written since the test began is copied. Keycloak in the
 * test JVM (the Framework's embedded server) logs through {@link JvmLogBuffer}.
 */
final class LogSource implements DiagnosticsSource {
    /** System property a runtime adapter sets to the path of the server's log file. */
    static final String SERVER_LOG_PROPERTY = "kctf.server.log.file";

    record Start(Path file, long offset, long bufferPosition) {}

    @Override public String id() { return "server-log"; }
    @Override public boolean runsWithoutTestResources() { return true; }

    @Override
    public Object begin(DiagnosticsContext context) throws IOException {
        JvmLogBuffer.install();
        String property = System.getProperty(SERVER_LOG_PROPERTY);
        Path file = property == null || property.isBlank() ? null : Path.of(property);
        return new Start(file, file != null && Files.exists(file) ? Files.size(file) : 0, JvmLogBuffer.position());
    }

    @Override
    public void collect(DiagnosticsContext context, Object begun, DiagnosticsBundle bundle) throws IOException {
        Start start = begun instanceof Start s ? s : new Start(null, 0, 0);
        int limit = context.settings().maxLogBytes();
        Path file = start.file();
        long offset = start.offset();
        if (file == null) {
            // The server starts with the first test, after this source began, so its log did not exist yet: read it from the start.
            String property = System.getProperty(SERVER_LOG_PROPERTY);
            if (property != null && !property.isBlank()) {
                file = Path.of(property);
                offset = 0;
                bundle.note("server-log: the server started during this test, so server.log is its log from startup");
            }
        }
        if (file != null && Files.exists(file)) {
            bundle.text("server.log", tail(file, offset, limit));
            start = new Start(file, offset, start.bufferPosition());
        }
        List<String> lines = JvmLogBuffer.since(start.bufferPosition());
        if (!lines.isEmpty()) bundle.text("jvm.log", tail(String.join("\n", lines) + "\n", limit));
        else if (start.file() == null) bundle.note("server-log: no server log was available (no log file is published and nothing was logged in the test JVM)");
    }

    static String tail(Path file, long offset, int limit) throws IOException {
        try (RandomAccessFile in = new RandomAccessFile(file.toFile(), "r")) {
            long length = in.length();
            long from = offset <= length ? offset : 0; // the log was rotated or replaced
            long size = length - from;
            long skip = Math.max(0, size - limit);
            in.seek(from + skip);
            byte[] bytes = new byte[(int) (size - skip)];
            in.readFully(bytes);
            String text = new String(bytes, StandardCharsets.UTF_8);
            return skip > 0 ? "[... " + skip + " earlier bytes omitted ...]\n" + text.substring(text.indexOf('\n') + 1) : text;
        }
    }

    static String tail(String text, int limit) {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
        if (bytes.length <= limit) return text;
        String cut = new String(bytes, bytes.length - limit, limit, StandardCharsets.UTF_8);
        return "[... " + (bytes.length - limit) + " earlier bytes omitted ...]\n" + cut.substring(cut.indexOf('\n') + 1);
    }
}
