package io.github.wadahiro.keycloak.testframework.embedded;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;

import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.browser.BrowserEngine;

/** Clients that differ only in {@code realmRef} are separate instances, each in its own realm. */
@KeycloakIntegrationTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class OidcClientRealmRefIT {
    @InjectRealm(ref = "first")
    ManagedRealm firstRealm;

    @InjectRealm(ref = "second")
    ManagedRealm secondRealm;

    @InjectOidcClient(realmRef = "first", browser = BrowserEngine.NONE)
    OidcClient firstClient;

    @InjectOidcClient(realmRef = "second", browser = BrowserEngine.NONE)
    OidcClient secondClient;

    @Test
    @Order(1)
    void eachClientBelongsToItsOwnRealm() {
        assertClientsMatchTheirRealms();
    }

    @Test
    @Order(2)
    void eachClientStillBelongsToItsOwnRealmInALaterTest() {
        assertClientsMatchTheirRealms();
    }

    private void assertClientsMatchTheirRealms() {
        assertNotSame(firstClient, secondClient);
        assertEquals(firstRealm.getName(), firstClient.config().getRealm());
        assertEquals(secondRealm.getName(), secondClient.config().getRealm());
    }
}
