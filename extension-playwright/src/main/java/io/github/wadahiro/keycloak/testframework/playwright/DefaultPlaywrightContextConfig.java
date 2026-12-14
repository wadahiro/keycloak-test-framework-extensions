package io.github.wadahiro.keycloak.testframework.playwright;

import com.microsoft.playwright.Browser;

/** Leaves the defaults untouched. */
public final class DefaultPlaywrightContextConfig implements PlaywrightContextConfig {
    @Override
    public Browser.NewContextOptions configure(Browser.NewContextOptions options) {
        return options;
    }
}
