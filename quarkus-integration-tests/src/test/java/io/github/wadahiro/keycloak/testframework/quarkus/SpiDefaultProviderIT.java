package io.github.wadahiro.keycloak.testframework.quarkus;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.server.KeycloakServerConfig;
import org.keycloak.testframework.server.KeycloakServerConfigBuilder;
import static org.junit.jupiter.api.Assertions.assertEquals;

/** Keycloak before 26 selects default providers while it builds, so the option has to reach the build step. */
@KeycloakIntegrationTest(config = SpiDefaultProviderIT.SelectedProviderConfig.class)
class SpiDefaultProviderIT {
    @InjectRealm
    ManagedRealm realm;

    @Test
    void appliesTheConfiguredDefaultProvider() throws Exception {
        var request = HttpRequest.newBuilder(URI.create(realm.getBaseUrl() + "/custom-test-spi/greeting")).GET().build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(200, response.statusCode(), response.body());
        assertEquals("selected:configured", response.body());
    }

    public static class SelectedProviderConfig implements KeycloakServerConfig {
        @Override
        public KeycloakServerConfigBuilder configure(KeycloakServerConfigBuilder builder) {
            return builder.dependency("io.github.wadahiro.keycloak.testframework", System.getProperty("quarkus.spi.fixture.artifact"))
                    .option("spi-kctf-greeting--provider", "selected")
                    .spiOption("kctf-greeting", "selected", "suffix", "configured");
        }
    }
}
