package io.github.wadahiro.keycloak.testframework.embedded;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import io.github.wadahiro.keycloak.testframework.time.InjectServerTime;
import io.github.wadahiro.keycloak.testframework.time.ServerTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.realm.ManagedRealm;
import static org.junit.jupiter.api.Assertions.*;

/** The clock is back on real time when the test method returns, before {@code @AfterEach} and resource cleanup. */
@KeycloakIntegrationTest
class ServerTimeCleanupIT {
    @InjectRealm(lifecycle = LifeCycle.METHOD) ManagedRealm realm;
    @InjectServerTime ServerTime time;
    // Created per test: a client built before the embedded server starts initializes the ForkJoinPool too early.
    private HttpClient http;

    @BeforeEach void createHttpClient() {
        http = HttpClient.newHttpClient();
    }

    @Test void leavesTheClockAhead() {
        time.set(Duration.ofHours(1));
    }

    @AfterEach void theServerIsOnRealTimeAgain() throws Exception {
        createClient();
        long issuedAt = issuedAt(accessToken());
        assertTrue(Math.abs(issuedAt - System.currentTimeMillis() / 1000) < 60, "iat=" + issuedAt);
    }

    private void createClient() {
        var client = new ClientRepresentation();
        client.setClientId("server-time");
        client.setSecret("server-time-secret");
        client.setPublicClient(false);
        client.setServiceAccountsEnabled(true);
        realm.admin().clients().create(client).close();
    }

    private void createClientIfMissing() {
        if (realm.admin().clients().findByClientId("server-time").isEmpty()) createClient();
    }

    private String post(String path, String form) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(realm.getBaseUrl() + path))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(form + "&client_id=server-time&client_secret=server-time-secret")).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response.body());
        return response.body();
    }

    private String accessToken() throws Exception {
        return post("/protocol/openid-connect/token", "grant_type=client_credentials&scope=openid")
                .replaceAll(".*\"access_token\":\"([^\"]+)\".*", "$1");
    }

    private boolean active(String token) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(realm.getBaseUrl() + "/protocol/openid-connect/userinfo"))
                .header("Authorization", "Bearer " + token).build();
        int status = http.send(request, HttpResponse.BodyHandlers.ofString()).statusCode();
        assertTrue(status == 200 || status == 401, "userinfo returned " + status);
        return status == 200;
    }

    private static long issuedAt(String token) {
        String payload = new String(java.util.Base64.getUrlDecoder().decode(token.split("[.]")[1]));
        return Long.parseLong(payload.replaceAll(".*\"iat\":([0-9]+).*", "$1"));
    }
}
