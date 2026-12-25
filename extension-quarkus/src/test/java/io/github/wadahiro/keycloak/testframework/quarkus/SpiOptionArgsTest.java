package io.github.wadahiro.keycloak.testframework.quarkus;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.server.KeycloakServerConfigBuilder;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpiOptionArgsTest {
    private static KeycloakServerConfigBuilder config() {
        return KeycloakServerConfigBuilder.startDev().spiOption("my-spi", "my-provider", "my-key", "a--b=c");
    }

    @Test void separatesSpiProviderAndKeyWithOneDashBeforeKeycloak263() throws Exception {
        for (String version : new String[] {"19.0.3", "25.0.6", "26.0.8", "26.2.0"}) {
            var args = QuarkusProcessServer.keycloakArgs(config(), version);
            assertTrue(args.contains("--spi-my-spi-my-provider-my-key=a--b=c"), version + " " + args);
        }
    }

    @Test void keepsTheDoubleDashFromKeycloak263() throws Exception {
        for (String version : new String[] {"26.3.0", "26.4.7", "26.8.3"}) {
            var args = QuarkusProcessServer.keycloakArgs(config(), version);
            assertTrue(args.contains("--spi-my-spi--my-provider--my-key=a--b=c"), version + " " + args);
        }
    }
}
