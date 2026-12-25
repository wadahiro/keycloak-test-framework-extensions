package io.github.wadahiro.keycloak.testframework.embedded;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import io.github.wadahiro.keycloak.testframework.time.InjectServerTime;
import io.github.wadahiro.keycloak.testframework.time.ServerTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.server.KeycloakServerConfig;
import org.keycloak.testframework.server.KeycloakServerConfigBuilder;
import static org.junit.jupiter.api.Assertions.*;

/** A provider that reads the system clock follows ServerTime, with nothing in the test or server configuration for it. */
@KeycloakIntegrationTest(config = ProviderClockIT.ServerConfig.class)
class ProviderClockIT {
    private static final List<String> READINGS = List.of("zoned", "instant", "local-date-time", "date", "calendar",
            "millis", "method-reference", "held-clock", "keycloak-time");
    private static final long HOUR = 3_600_000, TOLERANCE = 60_000;

    @InjectRealm ManagedRealm realm;
    @InjectServerTime ServerTime time;
    // Created per test: a client built before the embedded server starts initializes the ForkJoinPool too early.
    private HttpClient http;

    @BeforeEach void createHttpClient() {
        http = HttpClient.newHttpClient();
    }

    @Test void providerClocksFollowTheServerTime() throws Exception {
        assertReadings(0);
        time.set(Duration.ofHours(1));
        assertReadings(HOUR);
        time.set(Duration.ofHours(-2));
        assertReadings(-2 * HOUR);
        time.reset();
        assertReadings(0);
    }

    private void assertReadings(long expected) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(realm.getBaseUrl() + "/custom-test-spi/clock")).GET().build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response.body());
        Map<String, Long> values = new HashMap<>();
        for (String line : response.body().split("\n")) {
            values.put(line.substring(0, line.indexOf('=')), Long.parseLong(line.substring(line.indexOf('=') + 1)));
        }
        for (String name : READINGS) {
            long offset = values.get(name) - System.currentTimeMillis();
            assertTrue(Math.abs(offset - expected) < TOLERANCE, name + " is " + offset + " ms from real time, expected " + expected);
        }
    }

    public static class ServerConfig implements KeycloakServerConfig {
        @Override public KeycloakServerConfigBuilder configure(KeycloakServerConfigBuilder builder) {
            return builder.dependency("io.github.wadahiro.keycloak.testframework", System.getProperty("quarkus.spi.fixture.artifact"));
        }
    }
}
