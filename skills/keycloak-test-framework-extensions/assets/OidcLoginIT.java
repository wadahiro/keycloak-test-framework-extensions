// Put this in src/test/java/example/. It runs on the embedded server and through a runtime adapter.
package example;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.realm.UserBuilder;

import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@KeycloakIntegrationTest
public class OidcLoginIT {
    @InjectRealm(config = LoginRealm.class)
    ManagedRealm realm;

    // A client is created in the realm, and logins run in the test's Playwright session.
    @InjectOidcClient
    OidcClient app;

    @Test
    void browserLoginIssuesTokensForTheUser() {
        var flow = app.startLogin();
        flow.login("alice", "password");

        var authorization = flow.awaitAuthorizationResponse();   // does not throw: check redirected()
        assertTrue(authorization.redirected(), "authorization error: " + authorization.error());
        var tokens = app.doAccessTokenRequest(authorization.code());
        assertTrue(tokens.isSuccess(), tokens.getErrorDescription());
        assertNotNull(tokens.getAccessToken());
        var userInfo = app.doUserInfoRequest(tokens.getAccessToken());
        assertEquals("alice", userInfo.getUserInfo().getPreferredUsername());
    }

    static class LoginRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.users(UserBuilder.create("alice")
                    .name("Alice", "Example").email("alice@example.test").password("password"));
        }
    }
}
