package io.github.wadahiro.keycloak.testframework.visual;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;

import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;

/**
 * Captures a page and compares it with a baseline image kept in the test sources. Navigation and waiting for the right
 * page are the test's job; this class makes the rendering repeatable (animations, caret, scale, fonts, images, masks).
 * Baselines live in {@code <baseline dir>/<runtime>/<name>.png}, for example {@code visual/keycloak-26/login.png}.
 */
public final class Visual {
    private final String runtime = RuntimeName.detect(VisualConfig.load().runtime);

    /** Same as {@code assertMatches(name, page, VisualOptions.defaults())}. */
    public void assertMatches(String name, Page page) {
        assertMatches(name, page, VisualOptions.defaults());
    }

    /**
     * Captures the page (full page unless {@link VisualOptions#viewportOnly()}) and fails with an AssertionError unless
     * it matches the baseline. A missing baseline fails too, unless update mode writes it.
     *
     * @param name segments of {@code [A-Za-z0-9._-]} separated by {@code /}; use segments for variants: {@code "ja/login"}
     */
    public void assertMatches(String name, Page page, VisualOptions options) {
        fail(compare(name, page, options));
    }

    /**
     * Engine-neutral entry for journey helpers: captures the page of a Playwright {@link BrowserSession}. Other engines
     * throw with a pointer to {@link #assertMatches(String, BufferedImage)}, because masks and stabilisation need Playwright.
     */
    public void assertMatches(String name, BrowserSession session) {
        assertMatches(name, session, VisualOptions.defaults());
    }

    public void assertMatches(String name, BrowserSession session, VisualOptions options) {
        if (!"playwright".equals(session.engine())) {
            throw new IllegalStateException("Visual checks capture through Playwright, but this session uses " + session.engine()
                    + ". Use a Playwright session, or pass an image you captured yourself to assertMatches(name, BufferedImage).");
        }
        assertMatches(name, session.unwrap(Page.class), options);
    }

    /** Captures only the element's box. */
    public void assertMatches(String name, Locator element) {
        assertMatches(name, element, VisualOptions.defaults());
    }

    public void assertMatches(String name, Locator element, VisualOptions options) {
        fail(compare(name, element, options));
    }

    /**
     * Compares an image produced elsewhere (Selenium, a PDF renderer). No stabilisation and no masks: the caller owns
     * the capture.
     */
    public void assertMatches(String name, BufferedImage image) {
        fail(compare(name, image, VisualOptions.defaults()));
    }

    public VisualResult compare(String name, Page page) {
        return compare(name, page, VisualOptions.defaults());
    }

    /** Like {@link #assertMatches(String, Page, VisualOptions)} but returns the outcome instead of throwing for a mismatch or missing baseline. */
    public VisualResult compare(String name, Page page, VisualOptions options) {
        VisualEngine.validateName(name);
        VisualConfig config = VisualConfig.load();
        PlaywrightCapture.Captured c = PlaywrightCapture.page(page, options, config.timeoutMillis);
        return new VisualEngine(config, runtime).compare(name, c.image(), options, c.env(), c.info());
    }

    public VisualResult compare(String name, Locator element, VisualOptions options) {
        VisualEngine.validateName(name);
        VisualConfig config = VisualConfig.load();
        PlaywrightCapture.Captured c = PlaywrightCapture.element(element, options, config.timeoutMillis);
        return new VisualEngine(config, runtime).compare(name, c.image(), options, c.env(), c.info());
    }

    public VisualResult compare(String name, BufferedImage image, VisualOptions options) {
        VisualEngine.validateName(name);
        BaselineEnvironment env = BaselineEnvironment.current("chromium", "external");
        return new VisualEngine(VisualConfig.load(), runtime).compare(name, image, options, env,
                image.getWidth() + "x" + image.getHeight() + " (image supplied by the test)");
    }

    /** Fails if {@link #unresolvedMessageKeys(Page)} is not empty; the message lists every finding. */
    public void assertNoUnresolvedMessageKeys(Page page, String... allowed) {
        List<String> found = new ArrayList<>(unresolvedMessageKeys(page));
        found.removeIf(f -> Arrays.stream(allowed).anyMatch(a -> f.startsWith("\"" + a + "\" in ")));
        if (!found.isEmpty()) {
            StringBuilder m = new StringBuilder("Unresolved message keys on ").append(page.url()).append(" (").append(found.size()).append("):");
            found.forEach(f -> m.append("\n  ").append(f));
            throw new AssertionError(m.toString());
        }
    }

    /**
     * Texts on the page that look like an unresolved message key, each as {@code "<text>" in <where>}. Scans the visible
     * text, the title and attributes people see (button values, placeholders, titles, aria-labels, alt texts).
     */
    @SuppressWarnings("unchecked")
    public List<String> unresolvedMessageKeys(Page page) {
        List<String> found = new ArrayList<>();
        scan(found, page.locator("body").innerText(), "visible text");
        scan(found, page.title(), "<title>");
        Object attributes = page.evaluate("() => { const out = [];"
                + " const add = (el, attr, v) => { if (v) out.push([el.tagName.toLowerCase() + (el.id ? '#' + el.id : '') + '[' + attr + ']', v]); };"
                + " document.querySelectorAll('input[type=submit],input[type=button],input[type=reset]').forEach(e => add(e, 'value', e.value));"
                + " for (const attr of ['placeholder', 'title', 'aria-label', 'alt'])"
                + "   document.querySelectorAll('[' + attr + ']').forEach(e => add(e, attr, e.getAttribute(attr)));"
                + " return out; }");
        for (Object entry : (List<Object>) attributes) {
            List<Object> pair = (List<Object>) entry;
            scan(found, String.valueOf(pair.get(1)), String.valueOf(pair.get(0)));
        }
        return found;
    }

    private static void scan(List<String> found, String text, String where) {
        for (String key : MessageKeys.findIn(text)) found.add("\"" + key + "\" in " + where);
    }

    /** The runtime directory name in use, for example {@code keycloak-26}. */
    public String runtime() { return runtime; }

    private static void fail(VisualResult result) {
        if (!result.passed()) throw new AssertionError(result.message());
    }
}
