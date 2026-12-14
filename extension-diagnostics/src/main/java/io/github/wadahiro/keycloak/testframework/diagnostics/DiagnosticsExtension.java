package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.ServiceConfigurationError;
import java.util.ServiceLoader;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestWatcher;
import org.opentest4j.TestAbortedException;

/**
 * Collects a failed test's evidence. It runs in {@link AfterTestExecutionCallback}, which JUnit calls before any
 * {@code @AfterEach} and before the Framework cleans up or a snapshot is restored, so the evidence is the state the test
 * failed in. {@link TestWatcher} is the fallback for a failure before the test method ran (log and summary only).
 * Nothing in here may throw: a diagnostics problem must never replace the test's own failure.
 */
public final class DiagnosticsExtension implements BeforeEachCallback, AfterTestExecutionCallback, TestWatcher, AfterAllCallback {
    private static final ExtensionContext.Namespace NAMESPACE = ExtensionContext.Namespace.create(DiagnosticsExtension.class);
    /**
     * What each running test has begun, by the test's unique id. A {@link TestWatcher} callback comes after the test's
     * own store is closed, so this state cannot live in the store.
     */
    private static final Map<String, Run> RUNS = new java.util.concurrent.ConcurrentHashMap<>();
    private static final String CLASS_CAPTURED = "classCaptured";

    @Override
    public void beforeEach(ExtensionContext context) {
        try {
            DiagnosticsSettings settings = DiagnosticsSettings.load();
            if (settings.mode() == DiagnosticsSettings.Mode.OFF) return;
            DiagnosticsContext diagnostics = new DiagnosticsContext(context, settings);
            Map<String, Object> begun = new java.util.HashMap<>();
            Instant started = Instant.now();
            for (DiagnosticsSource source : sources()) {
                try {
                    begun.put(source.id(), source.begin(diagnostics));
                } catch (Exception | LinkageError failure) {
                    begun.put(source.id(), null);
                }
            }
            RUNS.put(context.getUniqueId(), new Run(new Begun(begun, started)));
        } catch (RuntimeException | LinkageError | ServiceConfigurationError failure) {
            report("could not start: ", failure);
        }
    }

    @Override
    public void afterTestExecution(ExtensionContext context) {
        try {
            DiagnosticsSettings settings = DiagnosticsSettings.load();
            if (settings.mode() == DiagnosticsSettings.Mode.OFF) return;
            Optional<Throwable> failure = context.getExecutionException().filter(e -> !(e instanceof TestAbortedException));
            if (failure.isEmpty() && settings.mode() != DiagnosticsSettings.Mode.ALWAYS) return;
            capture(context, settings, failure.orElse(null), false, RUNS.computeIfAbsent(context.getUniqueId(), id -> new Run(null)));
        } catch (RuntimeException | LinkageError | ServiceConfigurationError problem) {
            report("could not collect: ", problem);
        }
    }

    @Override
    public void testFailed(ExtensionContext context, Throwable cause) {
        Run run = RUNS.remove(context.getUniqueId());
        try {
            DiagnosticsSettings settings = DiagnosticsSettings.load();
            if (settings.mode() == DiagnosticsSettings.Mode.OFF) return;
            if (run != null && run.captured) return;
            capture(context, settings, cause, true, run == null ? new Run(null) : run);
        } catch (RuntimeException | LinkageError | ServiceConfigurationError problem) {
            report("could not collect: ", problem);
        }
    }

    @Override public void testSuccessful(ExtensionContext context) { RUNS.remove(context.getUniqueId()); }
    @Override public void testAborted(ExtensionContext context, Throwable cause) { RUNS.remove(context.getUniqueId()); }
    @Override public void testDisabled(ExtensionContext context, Optional<String> reason) { RUNS.remove(context.getUniqueId()); }

    @Override
    public void afterAll(ExtensionContext context) {
        try {
            DiagnosticsSettings settings = DiagnosticsSettings.load();
            if (settings.mode() == DiagnosticsSettings.Mode.OFF) return;
            Captured.finish(context.getStore(NAMESPACE).get(CLASS_CAPTURED, List.class), settings);
        } catch (RuntimeException | IOException | LinkageError | ServiceConfigurationError problem) {
            report("could not finish the index: ", problem);
        }
    }

    private void capture(ExtensionContext context, DiagnosticsSettings settings, Throwable failure, boolean withoutResources, Run run) {
        run.captured = true;
        Path directory = FileNames.testDirectory(settings.outputDir(), context.getRequiredTestClass().getName(),
                context.getRequiredTestMethod().getName(), context.getUniqueId());
        Begun begun = run.begun;
        DiagnosticsContext diagnostics = new DiagnosticsContext(context, settings);
        try {
            if (Files.exists(directory)) deleteTree(directory);
            Files.createDirectories(directory);
            DiagnosticsBundle bundle = new DiagnosticsBundle(directory, settings.redact());
            Map<String, String> status = new LinkedHashMap<>();
            String logTail = "";
            for (DiagnosticsSource source : sources()) {
                if (withoutResources && !source.runsWithoutTestResources()) continue;
                Object marker = begun == null ? null : begun.markers.get(source.id());
                status.put(source.id(), run(source, diagnostics, marker, bundle, settings));
            }
            if (failure != null) {
                java.io.StringWriter trace = new java.io.StringWriter();
                failure.printStackTrace(new java.io.PrintWriter(trace));
                bundle.text("failure.txt", trace.toString());
            }
            if (withoutResources) bundle.note("The test failed before its method ran, so only the server log was collected.");
            String log = Files.exists(directory.resolve("server.log")) ? Files.readString(directory.resolve("server.log"))
                    : Files.exists(directory.resolve("jvm.log")) ? Files.readString(directory.resolve("jvm.log")) : "";
            logTail = ConsoleReport.lastLines(log, 60);
            Summary summary = new Summary(context.getDisplayName().isEmpty() ? context.getRequiredTestMethod().getName() : context.getRequiredTestClass().getSimpleName() + "#" + context.getRequiredTestMethod().getName(),
                    context.getRequiredTestClass().getName(), context.getRequiredTestMethod().getName(),
                    failure == null ? "PASSED" : "FAILED", Instant.now().toString(),
                    failure == null ? null : failure.getClass().getName(), failure == null ? null : mask(settings, firstLine(failure.getMessage())),
                    bundle.files(), bundle.notes(), status);
            ReportWriter.writeTest(directory, summary, Map.of());
            ReportWriter.writeRoot(settings.outputDir());
            synchronized (this) {
                ExtensionContext classContext = context.getParent().orElse(context);
                @SuppressWarnings("unchecked")
                List<Captured> all = classContext.getStore(NAMESPACE).getOrComputeIfAbsent(CLASS_CAPTURED, k -> new ArrayList<Captured>(), List.class);
                all.add(new Captured(directory, summary));
            }
            if (failure != null && settings.console()) ConsoleReport.print(System.err, System.getenv(), summary, directory, logTail);
        } catch (IOException | RuntimeException | LinkageError problem) {
            report("could not write the bundle for " + context.getDisplayName() + ": ", problem);
        }
    }

    private static String run(DiagnosticsSource source, DiagnosticsContext context, Object marker, DiagnosticsBundle bundle, DiagnosticsSettings settings) {
        ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "kctf-diagnostics-" + source.id());
            thread.setDaemon(true);
            return thread;
        });
        long start = System.nanoTime();
        try {
            Future<?> result = executor.submit(() -> { source.collect(context, marker, bundle); return null; });
            try {
                result.get(settings.timeout().toMillis(), TimeUnit.MILLISECONDS);
                return "ok (" + TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) + " ms)";
            } catch (TimeoutException slow) {
                result.cancel(true);
                bundle.note(source.id() + ": gave up after " + settings.timeout().toMillis() + " ms; the server may be unresponsive");
                return "timeout";
            } catch (ExecutionException failure) {
                bundle.note(source.id() + ": " + failure.getCause());
                return "failed";
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                return "interrupted";
            }
        } finally {
            executor.shutdownNow();
        }
    }

    /** The built-in sources, then those other extensions list in {@code META-INF/services}. A broken one is skipped. */
    private static List<DiagnosticsSource> sources() {
        List<DiagnosticsSource> sources = new ArrayList<>(List.of(new LogSource(), new RealmSource()));
        java.util.Iterator<DiagnosticsSource> found = ServiceLoader.load(DiagnosticsSource.class, DiagnosticsSource.class.getClassLoader()).iterator();
        while (true) {
            try {
                if (!found.hasNext()) break;
                sources.add(found.next());
            } catch (ServiceConfigurationError | LinkageError unusable) {
                // an extension whose own dependencies are not on this class path; the iterator moves on
            }
        }
        return sources;
    }

    private static String mask(DiagnosticsSettings settings, String text) {
        return settings.redact() ? Redactor.redact(text) : text;
    }

    private static String firstLine(String message) {
        if (message == null) return null;
        int end = message.indexOf('\n');
        return end < 0 ? message : message.substring(0, end);
    }

    private static void deleteTree(Path directory) throws IOException {
        try (var walk = Files.walk(directory)) {
            for (Path path : walk.sorted(java.util.Comparator.reverseOrder()).collect(Collectors.toList())) Files.deleteIfExists(path);
        }
    }

    private static void report(String message) {
        System.err.println("[kctf-diagnostics] " + message);
    }

    private static void report(String message, Throwable cause) {
        StringBuilder where = new StringBuilder();
        for (StackTraceElement frame : cause.getStackTrace()) {
            if (frame.getClassName().startsWith("io.github.wadahiro")) { where.append(" at ").append(frame); break; }
        }
        report(message + cause + where);
    }

    private static final class Run {
        final Begun begun;
        volatile boolean captured;
        Run(Begun begun) { this.begun = begun; }
    }

    private record Begun(Map<String, Object> markers, Instant started) {}
}
