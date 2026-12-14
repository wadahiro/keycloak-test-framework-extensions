package io.github.wadahiro.keycloak.testframework.browser;

/** Which browser an injected client drives its logins in. */
public enum BrowserEngine {
    /** The Playwright session of the test ({@code @InjectPlaywright} with the client's {@code playwrightRef}); the default. */
    PLAYWRIGHT,
    /** The Framework's Selenium {@code ManagedWebDriver}, for tests that use the Framework's page objects. */
    SELENIUM,
    /** No browser: drive logins with {@code using(session)}. */
    NONE
}
