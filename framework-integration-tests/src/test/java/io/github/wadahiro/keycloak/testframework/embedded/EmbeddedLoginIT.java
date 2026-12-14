package io.github.wadahiro.keycloak.testframework.embedded;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.realm.UserBuilder;

import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;

/** Playwright and the OIDC client on the Framework's own embedded server: no runtime adapter on the classpath. */
@KeycloakIntegrationTest
public class EmbeddedLoginIT {
    @InjectRealm(config = Realm.class)
    ManagedRealm realm;

    @InjectOidcClient
    OidcClient app;

    @InjectPlaywright
    ManagedPlaywright pw;

    @Test
    void loginInTheSameJvm() {
        var flow = app.startLogin();
        flow.login("alice", "secret");
        var result = flow.awaitAuthorizationResponse();
        assertTrue(result.redirected(), "authorization error: " + result.error());
        assertNotNull(app.doAccessTokenRequest(result.code()).getAccessToken());
    }

    public static class Realm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.users(UserBuilder.create("alice").password("secret").email("alice@example.org").name("Alice", "Test"));
        }
    }
}
