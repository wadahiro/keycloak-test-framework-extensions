package io.github.wadahiro.keycloak.testframework.embedded;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import io.github.wadahiro.keycloak.testframework.time.InjectServerTime;
import io.github.wadahiro.keycloak.testframework.time.ServerTime;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.BeforeEach;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.testframework.admin.AdminClientFactory;
import org.keycloak.testframework.annotations.InjectAdminClientFactory;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;
import static org.junit.jupiter.api.Assertions.*;

/** The assertions are about what the server does, not about the offset the test process remembers. */
@KeycloakIntegrationTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ServerTimeIT {
    private static String earlierToken;

    @InjectRealm ManagedRealm realm;
    @InjectServerTime ServerTime time;
    @InjectAdminClientFactory AdminClientFactory adminClients;
    // Created per test: a client built before the embedded server starts initializes the ForkJoinPool too early.
    private HttpClient http;

    @BeforeEach void createHttpClient() {
        http = HttpClient.newHttpClient();
    }

    @Test @Order(1) void anOffsetExpiresATokenAndIsLeftSet() throws Exception {
        createClient();
        earlierToken = accessToken();
        assertTrue(active(earlierToken));
        time.set(Duration.ofHours(1));
        assertFalse(active(earlierToken));
    }

    @Test @Order(2) void theNextTestRunsOnRealTimeAgain() throws Exception {
        assertEquals(Duration.ZERO, time.get());
        createClientIfMissing();
        // A server still an hour ahead would issue a token that the previous one's lifetime does not cover.
        long issuedAt = issuedAt(accessToken());
        assertTrue(Math.abs(issuedAt - System.currentTimeMillis() / 1000) < 60, "iat=" + issuedAt);
    }

    @Test @Order(3) void aScheduledTaskRunsOnDemand() throws Exception {
        createClientIfMissing();
        var config = realm.admin().getRealmEventsConfig();
        config.setEventsEnabled(true);
        config.setEventsExpiration(60L);
        realm.admin().updateRealmEventsConfig(config);
        accessToken();
        int recorded = realm.admin().getEvents().size();
        assertTrue(recorded > 0);

        time.runScheduledTask("ClearExpiredEvents");
        assertEquals(recorded, realm.admin().getEvents().size(), "nothing has expired yet");

        time.set(Duration.ofHours(1));
        time.runScheduledTask("ClearExpiredEvents");
        assertEquals(0, realm.admin().getEvents().size());
        // The task is scheduled again, so it can run a second time.
        time.runScheduledTask("ClearExpiredEvents");
    }

    @Test @Order(4) void anUnknownTaskFailsTheTestButKeepsTheServer() throws Exception {
        var failure = assertThrows(IllegalStateException.class, () -> time.runScheduledTask("no such task"));
        assertTrue(failure.getMessage().contains("no such task"), failure.getMessage());
        createClientIfMissing();
        assertTrue(active(accessToken()));
    }

    @Test @Order(5) void adminClientsKeepWorkingAcrossClockChanges() {
        createClientIfMissing();
        var admin = passwordAdminClient();
        for (var offset : new Duration[]{Duration.ofHours(1), Duration.ofDays(1), Duration.ofHours(-1)}) {
            // Both clients hold a token from before the change.
            realm.admin().toRepresentation();
            admin.realm(realm.getName()).toRepresentation();
            time.set(offset);
            assertNotNull(realm.admin().toRepresentation().getId(), "moved by " + offset);
            assertNotNull(admin.realm(realm.getName()).toRepresentation().getId(), "moved by " + offset);
            time.reset();
            assertNotNull(realm.admin().toRepresentation().getId(), "back from " + offset);
            assertNotNull(admin.realm(realm.getName()).toRepresentation().getId(), "back from " + offset);
            // No call while the clock is moved: the sessions behind the tokens have to survive the round trip.
            time.set(offset);
            time.reset();
            assertNotNull(realm.admin().toRepresentation().getId(), "there and back " + offset);
            assertNotNull(admin.realm(realm.getName()).toRepresentation().getId(), "there and back " + offset);
        }
    }

    /** A client with a password grant and a user session, unlike the Framework's own. */
    private org.keycloak.admin.client.Keycloak passwordAdminClient() {
        var user = new org.keycloak.representations.idm.UserRepresentation();
        user.setUsername("time-admin");
        user.setEnabled(true);
        user.setFirstName("Time");
        user.setLastName("Admin");
        user.setEmail("time-admin@example.org");
        user.setEmailVerified(true);
        var password = new org.keycloak.representations.idm.CredentialRepresentation();
        password.setType("password");
        password.setValue("time-admin");
        password.setTemporary(false);
        user.setCredentials(java.util.List.of(password));
        realm.admin().users().create(user).close();
        var id = realm.admin().users().search("time-admin").get(0).getId();
        var management = realm.admin().clients().findByClientId("realm-management").get(0).getId();
        var role = realm.admin().clients().get(management).roles().get("realm-admin").toRepresentation();
        realm.admin().users().get(id).roles().clientLevel(management).add(java.util.List.of(role));
        return adminClients.create().realm(realm.getName()).clientId("admin-cli").grantType("password")
                .username("time-admin").password("time-admin").autoClose().build();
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
