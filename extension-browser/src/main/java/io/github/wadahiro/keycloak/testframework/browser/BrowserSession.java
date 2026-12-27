package io.github.wadahiro.keycloak.testframework.browser;

import java.time.Duration;
import java.util.function.Predicate;

/**
 * The few browser operations this project's journey helpers need, independent of the engine (Selenium or Playwright).
 * It is a tool for journey helpers, not a third browser API for test authors: a test that needs more calls
 * {@link #unwrap(Class)} and uses the engine's own API. A method is added only when a journey helper of this project
 * needs it. Selectors are CSS selectors; nothing else is portable.
 */
public interface BrowserSession {
    Duration DEFAULT_TIMEOUT = Duration.ofSeconds(10);

    /** Opens the URL and returns when the engine reports the navigation as finished. */
    void navigate(String url);

    String currentUrl();

    /** Blocks until the current URL satisfies the condition; throws AssertionError naming the last URL on timeout. */
    void waitForUrl(Predicate<String> condition, Duration timeout);

    /**
     * Waits for the first matching element to be visible, then types the value into it, replacing its content; throws
     * AssertionError naming the URL when that fails.
     */
    void fill(String cssSelector, String value);

    /** Waits for the first matching element to be visible, then clicks it; throws AssertionError like {@link #fill}. */
    void click(String cssSelector);

    /** The current value of the form field matched by {@code cssSelector}. */
    String value(String cssSelector);

    String title();

    /** Waits for the first matching element to be visible, then returns its visible text. */
    String text(String cssSelector);

    /** The visible text of the whole page. */
    String visibleText();

    /** Immediate check, without waiting: is the first matching element present and visible? */
    boolean isVisible(String cssSelector);

    /** Blocks until the first matching element is visible; throws AssertionError on timeout. */
    void waitForVisible(String cssSelector, Duration timeout);

    /**
     * Removes the browser's cookies. Selenium can only reach the origin of the current page; Playwright clears the
     * whole context. Clear server-side sessions with the admin API when a test needs a guaranteed fresh login.
     */
    void clearCookies();

    /**
     * PNG of the viewport.
     *
     * @throws UnsupportedOperationException when the engine cannot render (for example HtmlUnit)
     */
    byte[] screenshot();

    /** {@code "selenium"} or {@code "playwright"}, for messages. */
    String engine();

    /**
     * The engine object: {@code ManagedWebDriver} or {@code WebDriver} for Selenium; {@code Page},
     * {@code BrowserContext} or {@code ManagedPlaywright} for Playwright.
     *
     * @throws IllegalStateException naming the available types when {@code type} is not one of them
     */
    <T> T unwrap(Class<T> type);
}
