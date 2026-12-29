package io.github.wadahiro.keycloak.testframework.embedded;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;

import io.github.wadahiro.keycloak.testframework.browser.BrowserEngine;
import io.github.wadahiro.keycloak.testframework.saml.InjectSamlClient;
import io.github.wadahiro.keycloak.testframework.saml.SamlClient;

/** Clients that differ only in {@code realmRef} are separate instances, each in its own realm. */
@KeycloakIntegrationTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class SamlClientRealmRefIT {
    @InjectRealm(ref = "first")
    ManagedRealm firstRealm;

    @InjectRealm(ref = "second")
    ManagedRealm secondRealm;

    @InjectSamlClient(realmRef = "first", browser = BrowserEngine.NONE)
    SamlClient firstClient;

    @InjectSamlClient(realmRef = "second", browser = BrowserEngine.NONE)
    SamlClient secondClient;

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
        assertRegisteredIn(firstRealm, firstClient);
        assertRegisteredIn(secondRealm, secondClient);
    }

    private static void assertRegisteredIn(ManagedRealm realm, SamlClient client) {
        var registered = realm.admin().clients().findByClientId(client.getClientId());
        assertEquals(1, registered.size(), "clients in " + realm.getName());
        assertTrue(registered.get(0).getRedirectUris().contains(client.getAcsUrl()));
    }
}
