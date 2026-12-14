package io.github.wadahiro.keycloak.testframework.embedded;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.realm.ManagedRealm;

import io.github.wadahiro.keycloak.testframework.browser.BrowserEngine;
import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;
import io.github.wadahiro.keycloak.testframework.saml.InjectSamlClient;
import io.github.wadahiro.keycloak.testframework.saml.SamlClient;

/** A Playwright-only SAML test: the client logs in with the injected Playwright session and no Selenium browser is started. */
@KeycloakIntegrationTest
public class SamlPlaywrightOnlyIT {
    @InjectRealm(fromJson = "/saml-existing-client-realm.json")
    ManagedRealm realm;

    @InjectSamlClient(clientId = "https://sp.example.test/saml/metadata", lifecycle = LifeCycle.METHOD)
    SamlClient sp;

    @InjectPlaywright
    ManagedPlaywright playwright;

    @BeforeEach
    void endPreviousSessions() {
        realm.admin().users().search("alice").forEach(user -> realm.admin().users().get(user.getId()).logout());
    }

    @Test
    void loginRunsOnPlaywrightAlone() {
        var flow = sp.startLogin();
        flow.login("alice", "alice-password");
        assertEquals("alice@example.test", flow.awaitResult(30, TimeUnit.SECONDS).nameId());
    }

    @InjectSamlClient(ref = "none", lifecycle = LifeCycle.METHOD, browser = BrowserEngine.NONE)
    SamlClient noBrowser;

    @Test
    void aClientWithoutABrowserFailsClearly() {
        IllegalStateException e = assertThrows(IllegalStateException.class, noBrowser::startLogin);
        org.junit.jupiter.api.Assertions.assertTrue(e.getMessage().contains("using(session)"), e.getMessage());
    }
}
