package io.github.wadahiro.keycloak.testframework.embedded;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import io.github.wadahiro.keycloak.testframework.snapshot.InjectSnapshot;
import io.github.wadahiro.keycloak.testframework.snapshot.Snapshot;
import io.github.wadahiro.keycloak.testframework.time.InjectServerTime;
import io.github.wadahiro.keycloak.testframework.time.ServerTime;
import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.CredentialRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.realm.ManagedRealm;
import static org.junit.jupiter.api.Assertions.*;

/** A session of the snapshot's baseline that was removed while the clock was ahead comes back with a restore. */
@KeycloakIntegrationTest
class ServerTimeSessionRestoreIT {
    @InjectRealm(lifecycle = LifeCycle.CLASS) ManagedRealm realm;
    @InjectServerTime ServerTime time;
    @InjectSnapshot Snapshot snapshot;

    @Test void restoresASessionRemovedWhileAhead() throws Exception {
        var user = new UserRepresentation();
        user.setUsername("session");
        user.setEnabled(true);
        user.setFirstName("s");
        user.setLastName("s");
        user.setEmail("session@example.org");
        user.setEmailVerified(true);
        var password = new CredentialRepresentation();
        password.setType("password");
        password.setValue("session");
        password.setTemporary(false);
        user.setCredentials(List.of(password));
        realm.admin().users().create(user).close();
        var id = realm.admin().users().search("session").get(0).getId();
        var login = HttpRequest.newBuilder(URI.create(realm.getBaseUrl() + "/protocol/openid-connect/token"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("grant_type=password&client_id=admin-cli&username=session&password=session")).build();
        assertEquals(200, HttpClient.newHttpClient().send(login, HttpResponse.BodyHandlers.ofString()).statusCode());
        snapshot.capture();

        time.set(Duration.ofMinutes(5));
        realm.admin().users().get(id).logout();
        assertEquals(0, realm.admin().users().get(id).getUserSessions().size());
        time.reset();
        snapshot.restore();

        // Keycloak 26 removes a session that reappears after its removal asynchronously, so give that time to happen.
        Thread.sleep(2000);
        assertEquals(1, realm.admin().users().get(id).getUserSessions().size());
    }
}
