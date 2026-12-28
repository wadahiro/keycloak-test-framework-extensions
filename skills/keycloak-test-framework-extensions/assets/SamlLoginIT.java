// Put this in src/test/java/example/. It runs on the embedded server and through a runtime adapter.
package example;

import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.realm.UserBuilder;

import io.github.wadahiro.keycloak.testframework.saml.InjectSamlClient;
import io.github.wadahiro.keycloak.testframework.saml.SamlClient;
import io.github.wadahiro.keycloak.testframework.saml.SamlLoginResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@KeycloakIntegrationTest
public class SamlLoginIT {
    @InjectRealm(config = LoginRealm.class)
    ManagedRealm realm;

    // A SAML client is created in the realm, and logins run in the test's Playwright session.
    @InjectSamlClient
    SamlClient sp;

    @Test
    void browserLoginReturnsAValidatedAssertion() {
        var flow = sp.startLogin();
        flow.login("alice", "password");

        // Fails unless the response is signed by the realm and answers this request.
        SamlLoginResult result = flow.awaitResult(30, TimeUnit.SECONDS);
        assertEquals("alice", result.nameId());
        assertNotNull(result.sessionIndex());
    }

    static class LoginRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.users(UserBuilder.create("alice")
                    .name("Alice", "Example").email("alice@example.test").password("password"));
        }
    }
}
