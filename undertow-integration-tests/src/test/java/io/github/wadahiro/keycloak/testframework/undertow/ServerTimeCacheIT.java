package io.github.wadahiro.keycloak.testframework.undertow;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import io.github.wadahiro.keycloak.testframework.time.InjectServerTime;
import io.github.wadahiro.keycloak.testframework.time.ServerTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.RealmRepresentation;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.realm.ManagedRealm;
import static org.junit.jupiter.api.Assertions.*;

/**
 * The device flow's polling interval is nothing but an Infinispan lifespan, so it shows what the caches think the time
 * is. A first poll stores the entry, and a poll while it exists is answered with {@code slow_down}.
 */
@KeycloakIntegrationTest
class ServerTimeCacheIT {
    private static final int INTERVAL = 600;

    @InjectRealm(lifecycle = LifeCycle.CLASS) ManagedRealm realm;
    @InjectServerTime ServerTime time;
    private HttpClient http;

    @BeforeEach void createClient() {
        http = HttpClient.newHttpClient();
        var settings = new RealmRepresentation();
        settings.setOAuth2DevicePollingInterval(INTERVAL);
        settings.setOAuth2DeviceCodeLifespan(3 * INTERVAL);
        realm.admin().update(settings);
        if (!realm.admin().clients().findByClientId("device").isEmpty()) return;
        var client = new ClientRepresentation();
        client.setClientId("device");
        client.setPublicClient(true);
        client.setAttributes(Map.of("oauth2.device.authorization.grant.enabled", "true"));
        realm.admin().clients().create(client).close();
    }

    @Test void cacheLifespansPassWithTheClock() throws Exception {
        var device = deviceCode();
        assertEquals("authorization_pending", poll(device));
        assertEquals("slow_down", poll(device));
        time.set(Duration.ofSeconds(400));
        assertEquals("slow_down", poll(device));
        // The same offset again: had the clock been installed twice, this would be 800 seconds.
        time.set(Duration.ofSeconds(400));
        assertEquals("slow_down", poll(device));
        time.set(Duration.ofSeconds(INTERVAL + 1));
        assertEquals("authorization_pending", poll(device));
    }

    @Test void anEntryThatExpiredWhileAheadDoesNotComeBack() throws Exception {
        var device = deviceCode();
        assertEquals("authorization_pending", poll(device));
        time.set(Duration.ofSeconds(INTERVAL + 100));
        // Nothing reads the entry while the server is ahead.
        time.reset();
        assertEquals("authorization_pending", poll(device));
    }

    @Test void aNegativeOffsetDoesNotReachTheCaches() throws Exception {
        time.set(Duration.ofSeconds(-400));
        var device = deviceCode();
        assertEquals("authorization_pending", poll(device));
        time.reset();
        // Had the entry been written 400 seconds in the past, it would now be past the interval.
        time.set(Duration.ofSeconds(201));
        assertEquals("slow_down", poll(device));
    }

    private String deviceCode() throws Exception {
        String body = post("auth/device", "");
        assertTrue(body.contains("device_code"), body);
        return body.replaceAll(".*\"device_code\":\"([^\"]+)\".*", "$1");
    }

    private String poll(String deviceCode) throws Exception {
        String body = post("token", "grant_type=urn:ietf:params:oauth:grant-type:device_code&device_code=" + deviceCode);
        return body.replaceAll(".*\"error\":\"([^\"]+)\".*", "$1");
    }

    private String post(String endpoint, String form) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(realm.getBaseUrl() + "/protocol/openid-connect/" + endpoint))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("client_id=device&" + form)).build();
        return http.send(request, HttpResponse.BodyHandlers.ofString()).body();
    }
}
