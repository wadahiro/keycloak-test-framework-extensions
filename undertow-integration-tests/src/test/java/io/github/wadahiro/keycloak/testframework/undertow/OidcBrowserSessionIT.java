package io.github.wadahiro.keycloak.testframework.undertow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import io.github.wadahiro.keycloak.testframework.browser.BrowserEngine;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.realm.UserBuilder;
import org.keycloak.testframework.ui.annotations.InjectWebDriver;
import org.keycloak.testframework.ui.webdriver.ManagedWebDriver;

import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;
import io.github.wadahiro.keycloak.testframework.browser.SeleniumBrowserSession;
import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;

/** The same OIDC journey, unchanged, on Selenium and on Playwright through the engine-neutral BrowserSession. */
@KeycloakIntegrationTest
public class OidcBrowserSessionIT {
    @InjectRealm(config = UserRealm.class)
    ManagedRealm realm;

    @InjectOidcClient(browser = BrowserEngine.SELENIUM)
    OidcClient app;

    @InjectWebDriver
    ManagedWebDriver selenium;

    @InjectPlaywright
    ManagedPlaywright playwright;

    @BeforeEach
    void endLeftoverSessions() {
        realm.admin().logoutAll();
    }

    @Test
    void loginOnSelenium() {
        login(SeleniumBrowserSession.of(selenium), "selenium");
    }

    @Test
    void loginOnPlaywright() {
        login(playwright.session(), "playwright");
    }

    @Test
    void wrongPasswordDoesNotReachTheClient() {
        var flow = app.using(playwright.session()).startLogin();
        flow.login("alice", "wrong");
        flow.browser().waitForUrl(url -> url.contains("login-actions"), java.time.Duration.ofSeconds(5));
        assertTrue(flow.browser().currentUrl().contains("login-actions"));
    }

    private void login(BrowserSession session, String engine) {
        assertEquals(engine, session.engine());
        var flow = app.using(session).startLogin();
        flow.login("alice", "secret");

        var authorization = flow.awaitAuthorizationResponse();
        assertTrue(authorization.redirected(), "Current URL: " + session.currentUrl());
        assertNull(authorization.error());
        var tokens = app.doAccessTokenRequest(authorization.code());
        assertTrue(tokens.isSuccess(), tokens.getErrorDescription());
        var userInfo = app.doUserInfoRequest(tokens.getAccessToken());
        assertEquals("alice", userInfo.getUserInfo().getPreferredUsername());
    }

    public static class UserRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.users(UserBuilder.create("alice").password("secret").email("alice@example.org").name("Alice", "Test"));
        }
    }
}
