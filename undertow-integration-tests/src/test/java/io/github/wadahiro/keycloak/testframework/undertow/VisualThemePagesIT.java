package io.github.wadahiro.keycloak.testframework.undertow;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.server.KeycloakServerConfig;
import org.keycloak.testframework.server.KeycloakServerConfigBuilder;

import com.microsoft.playwright.Page;

import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.KeycloakPages;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;
import io.github.wadahiro.keycloak.testframework.providers.ProviderFiles;
import io.github.wadahiro.keycloak.testframework.visual.InjectVisual;
import io.github.wadahiro.keycloak.testframework.visual.Visual;
import io.github.wadahiro.keycloak.testframework.visual.VisualOptions;

/**
 * Visual checks of a CSS-only sample login theme. The comparison against baselines is off in this repository
 * ({@code kctf.visual.enabled=false}, because there is no reference environment yet); the pages are still captured,
 * masked and scanned for unresolved message keys.
 */
@KeycloakIntegrationTest(config = VisualThemePagesIT.ThemeServer.class)
public class VisualThemePagesIT {
    @InjectRealm(config = ThemedRealm.class)
    ManagedRealm realm;

    @InjectOidcClient
    OidcClient app;

    @InjectPlaywright
    ManagedPlaywright browser;

    @InjectVisual
    Visual visual;

    static final VisualOptions MASK_USERNAME = VisualOptions.defaults().mask("#username");

    @Test
    void loginPage() {
        Page page = browser.page();
        page.navigate(app.loginForm().build());
        page.locator("#username").waitFor();

        visual.assertNoUnresolvedMessageKeys(page);
        visual.assertMatches("login", page);
    }

    @Test
    void registerPage() {
        Page page = browser.page();
        page.navigate(app.loginForm().build());
        page.locator("a[href*='registration']").first().click();
        page.locator("#password-confirm").waitFor();

        visual.assertNoUnresolvedMessageKeys(page);
        visual.assertMatches("register", page);
    }

    @Test
    void resetPasswordPage() {
        Page page = browser.page();
        page.navigate(app.loginForm().build());
        page.locator("a[href*='reset-credentials']").first().click();
        page.locator("#username").waitFor();

        visual.assertNoUnresolvedMessageKeys(page);
        visual.assertMatches("reset-password", page);
    }

    @Test
    void invalidCredentialsPage() {
        Page page = browser.page();
        page.navigate(app.loginForm().build());
        KeycloakPages.login(page, "nobody-" + UUID.randomUUID(), "wrong");
        page.locator("#username").waitFor();
        assertTrue(page.locator("body").innerText().toLowerCase().contains("invalid"));

        visual.assertNoUnresolvedMessageKeys(page);
        visual.assertMatches("login-invalid-credentials", page, MASK_USERNAME);
    }

    @Test
    void loginPageInJapanese() {
        Page page = browser.page();
        page.navigate(app.loginForm().uiLocales("ja").build());
        page.locator("#username").waitFor();
        assertFalse(page.locator("body").innerText().contains("Username or email"), "the page is not rendered in Japanese");

        visual.assertNoUnresolvedMessageKeys(page);
        visual.assertMatches("ja/login", page);
    }

    @Test
    void loginPageOnAPhone() {
        Page page = browser.page();
        page.navigate(app.loginForm().build());
        page.locator("#username").waitFor();

        visual.assertMatches("mobile/login", page, VisualOptions.defaults().viewport(390, 844));
    }

    @Test
    void loginPageWithTheDarkColourScheme() {
        Page page = browser.page();
        page.navigate(app.loginForm().build());
        page.locator("#username").waitFor();

        visual.assertMatches("dark/login", page, VisualOptions.defaults().darkColorScheme());
    }

    @Test
    void loginPageInArabicRightToLeft() {
        Page page = browser.page();
        page.navigate(app.loginForm().uiLocales("ar").build());
        page.locator("#username").waitFor();
        // Older Keycloak versions ship no Arabic login messages and keep showing English.
        org.junit.jupiter.api.Assumptions.assumeFalse(page.locator("body").innerText().contains("Username or email"),
                "this Keycloak version has no Arabic login messages");

        visual.assertNoUnresolvedMessageKeys(page);
        visual.assertMatches("ar/login", page);
    }

    public static class ThemeServer implements KeycloakServerConfig {
        @Override
        public KeycloakServerConfigBuilder configure(KeycloakServerConfigBuilder config) {
            return ProviderFiles.add(config, "src/test/resources/vrt-theme");
        }
    }

    public static class ThemedRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.loginTheme("vrt-sample").registrationAllowed(true).resetPasswordAllowed(true)
                    .internationalizationEnabled(true).supportedLocales("en", "ja", "ar").defaultLocale("en");
        }
    }
}
