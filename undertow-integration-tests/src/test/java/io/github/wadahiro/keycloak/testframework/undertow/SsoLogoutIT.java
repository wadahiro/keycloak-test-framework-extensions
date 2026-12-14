package io.github.wadahiro.keycloak.testframework.undertow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.realm.UserBuilder;

import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.browser.AuthorizationResponse;
import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.PlaywrightBrowserSession;

/** Single sign-on across pages and browser contexts, and what a logout ends. */
@KeycloakIntegrationTest
public class SsoLogoutIT {
    @InjectRealm(config = SsoRealm.class)
    ManagedRealm realm;

    @InjectOidcClient
    OidcClient app;

    @InjectPlaywright
    ManagedPlaywright pw;

    @Test
    void ssoIsSharedByPagesOfOneContext() {
        signIn();
        var second = pw.newPage();
        second.navigate(app.loginForm().build());
        var result = AuthorizationResponse.await(PlaywrightBrowserSession.of(second), app.getRedirectUri());
        assertTrue(result.isSuccess(), "the second tab should have been signed in by the session cookie: " + result.error());
    }

    @Test
    void ssoIsNotSharedBetweenContexts() {
        signIn();
        var other = pw.newContext().newPage();
        other.navigate(app.loginForm().build());
        other.locator("#username").waitFor();
        assertEquals(1, other.locator("#username").count(), "a separate context must be asked to sign in");
    }

    @Test
    void logoutWithAnIdTokenHintEndsTheSession() {
        var flow = app.startLogin();
        flow.login("sam", "secret");
        var login = flow.awaitAuthorizationResponse();
        assertTrue(login.redirected(), "authorization error: " + login.error());
        var tokens = app.doAccessTokenRequest(login.code());
        assertNotNull(tokens.getIdToken());

        var page = pw.page();
        page.navigate(app.logoutForm().idTokenHint(tokens.getIdToken()).build());
        page.waitForLoadState();

        assertFalse(app.doRefreshTokenRequest(tokens.getRefreshToken()).isSuccess(), "the refresh token survived the logout");
        page.navigate(app.loginForm().build());
        page.locator("#username").waitFor();
        assertEquals(1, page.locator("#username").count(), "the browser is still signed in after the logout");
    }

    private void signIn() {
        var flow = app.startLogin();
        flow.login("sam", "secret");
        assertTrue(flow.awaitAuthorizationResponse().redirected(), "sign-in failed");
    }

    public static class SsoRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.users(UserBuilder.create("sam").password("secret").email("sam@example.org").name("Sam", "Sso"));
        }
    }
}
