package io.github.wadahiro.keycloak.testframework.time;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.keycloak.testframework.server.KeycloakServerConfigBuilder;

class ProviderClockOptOutTest {
    @AfterEach void clear() {
        System.clearProperty("kctf.provider-clock");
    }

    @Test void leavesTheServerConfigurationAlone() throws Exception {
        System.setProperty("kctf.provider-clock", "false");
        var config = KeycloakServerConfigBuilder.startDev();
        assertSame(config, new ProviderClockSupplier().intercept(config, null));
        // The builder changes itself, so look at what it would deploy.
        var dependencies = KeycloakServerConfigBuilder.class.getDeclaredMethod("toDependencies");
        dependencies.setAccessible(true);
        assertTrue(((java.util.Collection<?>) dependencies.invoke(config)).isEmpty());
    }
}
