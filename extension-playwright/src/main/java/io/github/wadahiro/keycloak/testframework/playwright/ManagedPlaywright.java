package io.github.wadahiro.keycloak.testframework.playwright;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.jboss.logging.Logger;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.keycloak.testframework.injection.ManagedTestResource;
import org.opentest4j.TestAbortedException;

import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;
import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.Playwright;
import com.microsoft.playwright.Tracing;

/**
 * One isolated browser session. Everything it returns is a plain Playwright object; this class only manages lifetime,
 * defaults and failure artefacts. Not thread-safe: use it on the test thread.
 */
public final class ManagedPlaywright extends ManagedTestResource
        implements io.github.wadahiro.keycloak.testframework.snapshot.ClientSideResource {
    private static final Logger LOG = Logger.getLogger(ManagedPlaywright.class);

    private final PlaywrightRuntime runtime;
    private final PlaywrightSettings settings;
    private final String baseUrl;
    private final PlaywrightContextConfig config;
    private final Supplier<ExtensionContext> currentTest;

    private final List<BrowserContext> contexts = new ArrayList<>();
    private BrowserContext context;
    private Page page;
    private Path outputDirectory;
    private boolean testActive;

    ManagedPlaywright(PlaywrightRuntime runtime, PlaywrightSettings settings, String baseUrl,
            PlaywrightContextConfig config, Supplier<ExtensionContext> currentTest) {
        this.runtime = runtime;
        this.settings = settings;
        this.baseUrl = baseUrl;
        this.config = config;
        this.currentTest = currentTest;
    }

    /** This session as an engine-neutral {@link BrowserSession}, for {@code client.using(pw.session())}. */
    public PlaywrightBrowserSession session() {
        return PlaywrightBrowserSession.of(this);
    }

    /** The default page of the session, created on first use. */
    public Page page() {
        if (page == null || page.isClosed()) page = context().newPage();
        return page;
    }

    /** A further page (tab) in the same context, sharing cookies with {@link #page()}. */
    public Page newPage() {
        return context().newPage();
    }

    /** The context behind {@link #page()}. Use it for cookies, storage state, routes and permissions. */
    public BrowserContext context() {
        if (context == null) context = createContext(options -> options);
        return context;
    }

    /** A second, independent context with the same options (another user in the same test). Traced and closed with this session. */
    public BrowserContext newContext() {
        return createContext(options -> options);
    }

    /**
     * Like {@link #newContext()}, with {@code customizer} applied after this module's defaults and the session's
     * {@link PlaywrightContextConfig}, for example to present a client certificate with
     * {@code options.setClientCertificates(...)}.
     */
    public BrowserContext newContext(java.util.function.UnaryOperator<Browser.NewContextOptions> customizer) {
        return createContext(customizer);
    }

    /** The shared browser. Do not close it. */
    public Browser browser() { return runtime.browser(); }

    /** The shared Playwright instance, for selectors, devices and API requests. */
    public Playwright playwright() { return runtime.playwright(); }

    /** The Keycloak base URL the context was created with. */
    public String baseUrl() { return baseUrl; }

    /** Directory this test's artefacts go to: {@code <output>/<TestClass>/<method>[-<n>]/}. */
    public Path outputDirectory() {
        if (outputDirectory == null) {
            ExtensionContext test = currentTest.get();
            String className = test != null && test.getTestClass().isPresent() ? test.getTestClass().get().getName() : "unknown";
            String method = test != null && test.getTestMethod().isPresent() ? test.getTestMethod().get().getName() : "unknown";
            outputDirectory = FailureArtifacts.directory(settings.outputDir, className, method, test == null ? null : test.getUniqueId());
        }
        return outputDirectory;
    }

    /** Closes every page and context of this session and starts over with no cookies and no storage. Pages obtained earlier are closed. */
    public void reset() {
        closeContexts(false);
    }

    /** Called by the Framework after each test: writes failure artefacts, then behaves like {@link #reset()}. */
    @Override
    public void runCleanup() {
        finishTest();
    }

    // ---- lifecycle used by PlaywrightSupplier ----

    void beginTest() {
        outputDirectory = null;
        testActive = true;
        deleteQuietly(outputDirectory());
    }

    void finishTest() {
        if (!testActive) return;
        testActive = false;
        FailureArtifacts.Outcome outcome = outcome();
        closeContexts(true, outcome);
    }

    void shutdown() {
        closeContexts(false);
    }

    private FailureArtifacts.Outcome outcome() {
        ExtensionContext test = currentTest.get();
        if (test == null) return FailureArtifacts.Outcome.PASSED;
        return test.getExecutionException()
                .map(e -> e instanceof TestAbortedException ? FailureArtifacts.Outcome.ABORTED : FailureArtifacts.Outcome.FAILED)
                .orElse(FailureArtifacts.Outcome.PASSED);
    }

    private BrowserContext createContext(java.util.function.UnaryOperator<Browser.NewContextOptions> customizer) {
        Browser.NewContextOptions options = new Browser.NewContextOptions()
                .setBaseURL(baseUrl.endsWith("/") ? baseUrl : baseUrl + "/")
                .setIgnoreHTTPSErrors(settings.ignoreHttpsErrors)
                .setLocale(settings.locale)
                .setTimezoneId(settings.timezone)
                .setViewportSize(settings.viewportWidth, settings.viewportHeight)
                .setDeviceScaleFactor(1)
                .setColorScheme(com.microsoft.playwright.options.ColorScheme.LIGHT)
                .setReducedMotion(com.microsoft.playwright.options.ReducedMotion.REDUCE);
        options = customizer.apply(config.configure(options));
        if (settings.video != PlaywrightSettings.Mode.OFF) {
            options.setRecordVideoDir(outputDirectory().resolve("videos"));
        }
        BrowserContext created = runtime.browser().newContext(options);
        created.setDefaultTimeout(settings.timeoutMillis);
        if (settings.trace != PlaywrightSettings.Mode.OFF) {
            created.tracing().start(new Tracing.StartOptions().setScreenshots(true).setSnapshots(true).setSources(false));
        }
        contexts.add(created);
        return created;
    }

    private void closeContexts(boolean writeArtifacts) {
        closeContexts(writeArtifacts, FailureArtifacts.Outcome.PASSED);
    }

    private void closeContexts(boolean writeArtifacts, FailureArtifacts.Outcome outcome) {
        Path dir = outputDirectory();
        boolean keepTrace = writeArtifacts && FailureArtifacts.keep(settings.trace, outcome);
        boolean keepShots = writeArtifacts && FailureArtifacts.keep(settings.screenshot, outcome);
        boolean keepVideo = writeArtifacts && FailureArtifacts.keep(settings.video, outcome);
        int index = 0;
        for (BrowserContext c : contexts) {
            try {
                if (keepShots) {
                    for (Page p : c.pages()) {
                        if (p.isClosed()) continue;
                        try {
                            Files.createDirectories(dir);
                            p.screenshot(new Page.ScreenshotOptions().setPath(dir.resolve("page-" + (++index) + ".png")));
                            LOG.infof("Playwright failure artefact: %s (page %s, title '%s')", dir, p.url(), p.title());
                        } catch (IOException | RuntimeException e) {
                            LOG.warn("Could not capture a failure screenshot", e);
                        }
                    }
                }
                if (settings.trace != PlaywrightSettings.Mode.OFF) {
                    Tracing.StopOptions stop = new Tracing.StopOptions();
                    if (keepTrace) {
                        Files.createDirectories(dir);
                        stop.setPath(dir.resolve("trace" + (contexts.indexOf(c) == 0 ? "" : "-" + contexts.indexOf(c)) + ".zip"));
                    }
                    c.tracing().stop(stop);
                }
            } catch (IOException | RuntimeException e) {
                LOG.warn("Could not write Playwright failure artefacts", e);
            } finally {
                try {
                    c.close();
                } catch (RuntimeException e) {
                    LOG.debug("Closing a Playwright context failed", e);
                }
            }
        }
        contexts.clear();
        context = null;
        page = null;
        // Videos are finalised when their context closes; drop them unless this test keeps them.
        if (writeArtifacts && settings.video != PlaywrightSettings.Mode.OFF && !keepVideo) deleteQuietly(dir.resolve("videos"));
    }

    private static void deleteQuietly(Path dir) {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException ignored) {
            // a stale artefact is harmless
        }
    }
}
