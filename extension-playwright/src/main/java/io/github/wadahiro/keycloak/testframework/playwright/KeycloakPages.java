package io.github.wadahiro.keycloak.testframework.playwright;

import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.server.KeycloakUrls;

import com.microsoft.playwright.Page;

import io.github.wadahiro.keycloak.testframework.browser.KeycloakLogin;

/**
 * Small conveniences for Keycloak's own pages. There are deliberately no page objects: the account and admin consoles
 * differ too much between Keycloak 15 and 26. Use Playwright's own role and text locators for those.
 */
public final class KeycloakPages {
    private KeycloakPages() {}

    /** Fills and submits Keycloak's login form, as {@link KeycloakLogin#submit} does. */
    public static void login(Page page, String username, String password) {
        KeycloakLogin.submit(PlaywrightBrowserSession.of(page), username, password);
    }

    /** {@code <realm base URL>/account}. */
    public static String accountConsoleUrl(ManagedRealm realm) {
        return realm.getBaseUrl() + "/account";
    }

    /** {@code <server base>/admin/<realm>/console/}. */
    public static String adminConsoleUrl(KeycloakUrls urls, String realm) {
        return urls.getBase() + "/admin/" + realm + "/console/";
    }
}
