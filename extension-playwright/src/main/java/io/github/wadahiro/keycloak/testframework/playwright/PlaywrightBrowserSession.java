package io.github.wadahiro.keycloak.testframework.playwright;

import java.time.Duration;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.microsoft.playwright.BrowserContext;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.PlaywrightException;
import com.microsoft.playwright.options.WaitForSelectorState;

import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;

/** A {@link BrowserSession} over a Playwright page, so engine-neutral journey helpers also run on Playwright. */
public final class PlaywrightBrowserSession implements BrowserSession {
    private final Supplier<Page> page;
    private final ManagedPlaywright session;

    private PlaywrightBrowserSession(Supplier<Page> page, ManagedPlaywright session) {
        this.page = page;
        this.session = session;
    }

    /** Uses the session's default page each time, so it keeps working after {@link ManagedPlaywright#reset()}. */
    public static PlaywrightBrowserSession of(ManagedPlaywright session) {
        return new PlaywrightBrowserSession(session::page, session);
    }

    public static PlaywrightBrowserSession of(Page page) {
        return new PlaywrightBrowserSession(() -> page, null);
    }

    @Override
    public void navigate(String url) {
        page.get().navigate(url);
    }

    @Override
    public String currentUrl() {
        return page.get().url();
    }

    @Override
    public void waitForUrl(Predicate<String> condition, Duration timeout) {
        Page p = page.get();
        try {
            p.waitForURL(condition, new Page.WaitForURLOptions().setTimeout(timeout.toMillis()));
        } catch (PlaywrightException e) {
            throw new AssertionError("The browser URL did not meet the condition within " + timeout + ". Last URL: " + p.url(), e);
        }
    }

    @Override
    public void fill(String cssSelector, String value) {
        Page p = page.get();
        try {
            p.locator(cssSelector).first().fill(value);
        } catch (PlaywrightException e) {
            throw new AssertionError("Could not fill '" + cssSelector + "' on " + p.url(), e);
        }
    }

    @Override
    public String value(String cssSelector) {
        return page.get().locator(cssSelector).first().inputValue();
    }

    @Override
    public void click(String cssSelector) {
        Page p = page.get();
        try {
            p.locator(cssSelector).first().click();
        } catch (PlaywrightException e) {
            throw new AssertionError("Could not click '" + cssSelector + "' on " + p.url(), e);
        }
    }

    @Override
    public String title() {
        return page.get().title();
    }

    @Override
    public String text(String cssSelector) {
        return page.get().locator(cssSelector).first().innerText();
    }

    @Override
    public String visibleText() {
        return page.get().locator("body").innerText();
    }

    @Override
    public boolean isVisible(String cssSelector) {
        return page.get().locator(cssSelector).first().isVisible();
    }

    @Override
    public void waitForVisible(String cssSelector, Duration timeout) {
        Page p = page.get();
        try {
            p.locator(cssSelector).first().waitFor(new Locator.WaitForOptions().setState(WaitForSelectorState.VISIBLE).setTimeout(timeout.toMillis()));
        } catch (PlaywrightException e) {
            throw new AssertionError("'" + cssSelector + "' was not visible within " + timeout + " on " + p.url(), e);
        }
    }

    @Override
    public void clearCookies() {
        page.get().context().clearCookies();
    }

    @Override
    public byte[] screenshot() {
        return page.get().screenshot();
    }

    @Override
    public String engine() { return "playwright"; }

    @Override
    @SuppressWarnings("unchecked")
    public <T> T unwrap(Class<T> type) {
        Page p = page.get();
        if (type.isInstance(p)) return (T) p;
        BrowserContext context = p.context();
        if (type.isInstance(context)) return (T) context;
        if (session != null && type.isInstance(session)) return (T) session;
        throw new IllegalStateException("A Playwright session unwraps to Page, BrowserContext or ManagedPlaywright, not " + type.getName());
    }
}
