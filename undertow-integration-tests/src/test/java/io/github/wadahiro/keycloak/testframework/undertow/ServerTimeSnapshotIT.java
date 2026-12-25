package io.github.wadahiro.keycloak.testframework.undertow;

import java.time.Duration;
import io.github.wadahiro.keycloak.testframework.snapshot.ResetKeycloakState;
import io.github.wadahiro.keycloak.testframework.time.InjectServerTime;
import io.github.wadahiro.keycloak.testframework.time.ServerTime;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.testframework.annotations.InjectAdminClient;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.realm.ManagedRealm;
import static org.junit.jupiter.api.Assertions.*;

/** A task run on demand and the snapshot's gate, which holds scheduled tasks during a restore, work together. */
@KeycloakIntegrationTest
@ResetKeycloakState
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ServerTimeSnapshotIT {
    @InjectRealm(lifecycle = LifeCycle.CLASS) ManagedRealm realm;
    @InjectServerTime ServerTime time;

    @InjectAdminClient Keycloak admin;

    private static long issuedAt(String token) {
        String payload = new String(java.util.Base64.getUrlDecoder().decode(token.split("[.]")[1]));
        return Long.parseLong(payload.replaceAll(".*\"iat\":([0-9]+).*", "$1"));
    }

    @Test @Order(1) void runsTasksWithTheClockAhead() {
        time.set(Duration.ofDays(1));
        time.runScheduledTask("ClearExpiredEvents");
        time.runScheduledTask("ClearExpiredEvents");
    }

    @Test @Order(2) void theRestoreAndTheNextRunStillWork() throws Exception {
        long issuedAt = issuedAt(admin.tokenManager().grantToken().getToken());
        assertTrue(Math.abs(issuedAt - System.currentTimeMillis() / 1000) < 60, "iat=" + issuedAt);
        assertNotNull(realm.admin().toRepresentation().getId());
        time.runScheduledTask("ClearExpiredEvents");
    }
}
