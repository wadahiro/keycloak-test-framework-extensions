package io.github.wadahiro.keycloak.testframework.playwright;

import java.util.ArrayList;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.BrowserType;
import com.microsoft.playwright.Playwright;

/** Holds the Playwright driver connection and one launched {@link Browser}, shared by the whole test run. */
public final class PlaywrightRuntime implements AutoCloseable {
    private final Playwright playwright;
    private final Browser browser;

    PlaywrightRuntime(PlaywrightSettings settings) {
        Playwright pw = null;
        try {
            pw = Playwright.create();
            BrowserType type;
            switch (settings.browser) {
                case "firefox": type = pw.firefox(); break;
                case "webkit": type = pw.webkit(); break;
                default: type = pw.chromium();
            }
            BrowserType.LaunchOptions options = new BrowserType.LaunchOptions()
                    .setHeadless(settings.headless)
                    .setSlowMo(settings.slowMo);
            if (!settings.channel.isEmpty()) options.setChannel(settings.channel);
            if (!settings.args.isEmpty()) options.setArgs(new ArrayList<>(settings.args));
            this.browser = type.launch(options);
            this.playwright = pw;
        } catch (RuntimeException e) {
            if (pw != null) pw.close();
            throw new IllegalStateException("Could not start Playwright browser '" + settings.browser + "': " + e.getMessage()
                    + "\nInstall the browser with: mvn exec:java -Dexec.mainClass=com.microsoft.playwright.CLI"
                    + " -Dexec.classpathScope=test -Dexec.args=\"install --with-deps " + settings.browser + "\""
                    + "\nThe browser cache can be relocated with PLAYWRIGHT_BROWSERS_PATH; "
                    + "PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1 disables the automatic download.", e);
        }
    }

    public Playwright playwright() { return playwright; }

    public Browser browser() { return browser; }

    @Override
    public void close() {
        try {
            browser.close();
        } finally {
            playwright.close();
        }
    }

}
