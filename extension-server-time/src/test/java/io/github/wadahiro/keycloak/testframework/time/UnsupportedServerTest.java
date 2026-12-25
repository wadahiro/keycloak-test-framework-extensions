package io.github.wadahiro.keycloak.testframework.time;

import java.lang.reflect.Proxy;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.keycloak.testframework.server.KeycloakServer;
import static org.junit.jupiter.api.Assertions.*;

/** Every test of a project requests {@link ServerTime}, so a server without support must only fail when it is used. */
class UnsupportedServerTest {
    private final KeycloakServer server = (KeycloakServer) Proxy.newProxyInstance(getClass().getClassLoader(),
            new Class<?>[]{KeycloakServer.class}, (proxy, method, args) -> {
                throw new AssertionError("The server must not be touched: " + method.getName());
            });

    @Test void isCreatedAndCleanedUpWithoutTouchingTheServer() {
        var time = ServerTimeExtension.ServerTimeSupplier.forServer(server);
        assertEquals(Duration.ZERO, time.get());
        time.runCleanup();
    }

    @Test void failsWhenItIsUsed() {
        var time = ServerTimeExtension.ServerTimeSupplier.forServer(server);
        var set = assertThrows(IllegalStateException.class, () -> time.set(Duration.ofHours(1)));
        assertTrue(set.getMessage().contains("runtime adapter"), set.getMessage());
        assertThrows(IllegalStateException.class, () -> time.runScheduledTask("ClearExpiredEvents"));
        assertEquals(Duration.ZERO, time.get());
    }
}
