package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/** Keeps the most recent log lines of the test JVM, which is where an embedded Keycloak logs. */
final class JvmLogBuffer extends Handler {
    private static final int CAPACITY = 20_000;
    private static JvmLogBuffer installed;

    private final Deque<String> lines = new ArrayDeque<>();
    private long written;

    static synchronized void install() {
        if (installed != null) return;
        installed = new JvmLogBuffer();
        installed.setLevel(java.util.logging.Level.ALL);
        Logger root = Logger.getLogger("");
        root.addHandler(installed);
        attachToJBossLogManager(root, installed);
    }

    /**
     * Keycloak logs through JBoss Log Manager's own context, which is not {@code java.util.logging}'s root logger unless
     * that manager is the JVM's. Attach to its root too, found by reflection so this module needs no JBoss dependency.
     */
    private static void attachToJBossLogManager(Logger julRoot, Handler handler) {
        try {
            Class<?> context = Class.forName("org.jboss.logmanager.LogContext");
            Object logContext = context.getMethod("getLogContext").invoke(null);
            Object jbossRoot = context.getMethod("getLogger", String.class).invoke(logContext, "");
            if (jbossRoot != julRoot) jbossRoot.getClass().getMethod("addHandler", Handler.class).invoke(jbossRoot, handler);
        } catch (ReflectiveOperationException | LinkageError notPresent) {
            // no JBoss Log Manager: the JUL root is all there is
        }
    }

    static long position() {
        JvmLogBuffer buffer = installed;
        return buffer == null ? 0 : buffer.written();
    }

    static List<String> since(long position) {
        JvmLogBuffer buffer = installed;
        return buffer == null ? List.of() : buffer.linesSince(position);
    }

    private synchronized long written() { return written; }

    private synchronized List<String> linesSince(long position) {
        long available = Math.min(lines.size(), written - position);
        if (available <= 0) return List.of();
        List<String> all = new ArrayList<>(lines);
        return all.subList((int) (all.size() - available), all.size());
    }

    @Override
    public synchronized void publish(LogRecord record) {
        if (record == null) return;
        StringBuilder line = new StringBuilder()
                .append(Instant.ofEpochMilli(record.getMillis())).append(' ')
                .append(record.getLevel()).append(' ')
                .append('[').append(record.getLoggerName()).append("] ")
                .append(format(record));
        if (record.getThrown() != null) {
            StringWriter trace = new StringWriter();
            record.getThrown().printStackTrace(new PrintWriter(trace));
            line.append('\n').append(trace.toString().stripTrailing());
        }
        if (lines.size() == CAPACITY) lines.removeFirst();
        lines.addLast(line.toString());
        written++;
    }

    private static String format(LogRecord record) {
        try {
            if (record.getClass().getName().equals("org.jboss.logmanager.ExtLogRecord")) {
                return String.valueOf(record.getClass().getMethod("getFormattedMessage").invoke(record));
            }
            String message = record.getMessage();
            Object[] parameters = record.getParameters();
            if (message == null || parameters == null || parameters.length == 0) return String.valueOf(message);
            return message.contains("{0") || message.contains("{1") ? java.text.MessageFormat.format(message, parameters) : String.format(message, parameters);
        } catch (RuntimeException | ReflectiveOperationException badFormat) {
            return String.valueOf(record.getMessage());
        }
    }

    @Override public void flush() {}
    @Override public void close() {}
}
