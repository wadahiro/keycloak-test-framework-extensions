package io.github.wadahiro.keycloak.testframework.undertow;

import org.junit.jupiter.api.Test;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.testframework.config.Config;
import org.keycloak.testframework.injection.Extensions;
import org.keycloak.testframework.server.KeycloakServer;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The adapter's defaults are selected by configuration, not by where the adapter happens to be on the classpath. The
 * Framework derives each key from a value type alias, so a misspelt key is silently ignored.
 */
class UndertowDefaultSuppliersTest {
    @Test void theAdapterSelectsItsSuppliers() {
        Extensions.getInstance();
        assertEquals("undertow-process", Config.getSelectedSupplier(KeycloakServer.class));
        assertEquals("undertow-admin", Config.getSelectedSupplier(Keycloak.class));
    }
}
