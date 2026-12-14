package io.github.wadahiro.keycloak.testframework.undertow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.ui.annotations.InjectWebDriver;
import org.keycloak.testframework.ui.webdriver.ManagedWebDriver;

import io.github.wadahiro.keycloak.testframework.browser.BrowserEngine;
import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;
import io.github.wadahiro.keycloak.testframework.browser.SeleniumBrowserSession;
import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;
import io.github.wadahiro.keycloak.testframework.saml.InjectSamlClient;
import io.github.wadahiro.keycloak.testframework.saml.SamlClient;

/** The same SAML journeys on Selenium and on Playwright, and the BrowserSession operations on both engines. */
@KeycloakIntegrationTest
public class SamlBrowserSessionIT {
    private static final String CLIENT_ID = "https://sp.example.test/saml/metadata";

    @InjectRealm(fromJson = "/saml-existing-client-realm.json")
    ManagedRealm realm;

    @InjectSamlClient(clientId = CLIENT_ID, lifecycle = LifeCycle.METHOD, browser = BrowserEngine.SELENIUM)
    SamlClient sp;

    @InjectWebDriver
    ManagedWebDriver selenium;

    @InjectPlaywright
    ManagedPlaywright playwright;

    @BeforeEach
    void endPreviousSessions() {
        realm.admin().users().search("alice").forEach(user -> realm.admin().users().get(user.getId()).logout());
    }

    @Test
    void spInitiatedLoginOnSelenium() {
        spInitiated(sp.using(SeleniumBrowserSession.of(selenium)));
    }

    @Test
    void spInitiatedLoginOnPlaywright() {
        spInitiated(sp.using(playwright.session()));
    }

    @Test
    void idpInitiatedLoginOnPlaywright() {
        var flow = sp.using(playwright.session()).startIdpInitiatedLogin();
        flow.login("alice", "alice-password");
        var result = flow.awaitResult(30, TimeUnit.SECONDS);
        assertEquals("alice@example.test", result.nameId());
        assertEquals("/dashboard", result.relayState());
    }

    @Test
    void sessionOperationsBehaveTheSameOnBothEngines() {
        for (BrowserSession session : new BrowserSession[] {SeleniumBrowserSession.of(selenium), playwright.session()}) {
            var flow = sp.using(session).startLogin();
            session.waitForVisible("#username", java.time.Duration.ofSeconds(10));
            assertTrue(session.isVisible("#kc-login"), session.engine());
            assertTrue(session.isVisible("#username"), session.engine());
            assertTrue(!session.isVisible("#does-not-exist"), session.engine());
            assertTrue(session.visibleText().toLowerCase().contains("sign in"), session.engine() + ": " + session.visibleText());
            assertTrue(!session.title().isEmpty(), session.engine());
            try {
                byte[] png = session.screenshot();
                assertTrue(png.length > 100 && png[1] == 'P' && png[2] == 'N' && png[3] == 'G', session.engine());
            } catch (UnsupportedOperationException htmlUnit) {
                assertEquals("selenium", session.engine(), "only a non-rendering Selenium driver may refuse screenshots");
            }
            session.clearCookies();
            // the pending login is abandoned; the next loop iteration starts a fresh one
            realm.admin().users().search("alice").forEach(user -> realm.admin().users().get(user.getId()).logout());
            org.junit.jupiter.api.Assertions.assertNotNull(flow.browser());
        }
    }

    private void spInitiated(SamlClient client) {
        var flow = client.startLogin();
        flow.login("alice", "alice-password");
        var result = flow.awaitResult(30, TimeUnit.SECONDS);
        assertEquals("alice@example.test", result.nameId());
        assertEquals(java.util.List.of("Alice"), result.attributes().get("givenName"));
    }
}
