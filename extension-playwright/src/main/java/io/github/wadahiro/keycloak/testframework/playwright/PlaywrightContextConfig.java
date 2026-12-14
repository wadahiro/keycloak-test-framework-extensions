package io.github.wadahiro.keycloak.testframework.playwright;

import com.microsoft.playwright.Browser;

/** Receives Playwright's own options object, pre-filled with this module's defaults, and returns it. Needs a public no-arg constructor. */
public interface PlaywrightContextConfig {
    Browser.NewContextOptions configure(Browser.NewContextOptions options);
}
