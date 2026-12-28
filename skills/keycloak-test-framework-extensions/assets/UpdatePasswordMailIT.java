// Put this in src/test/java/example/. It runs on the embedded server and through a runtime adapter.
package example;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.realm.UserBuilder;

import io.github.wadahiro.keycloak.testframework.mail.InjectMailInbox;
import io.github.wadahiro.keycloak.testframework.mail.Mail;
import io.github.wadahiro.keycloak.testframework.mail.MailInbox;

import static org.junit.jupiter.api.Assertions.assertEquals;

@KeycloakIntegrationTest
public class UpdatePasswordMailIT {
    @InjectRealm(config = MailRealm.class)
    ManagedRealm realm;

    @InjectMailInbox
    MailInbox mail;

    @Test
    void requiredActionsMailCarriesALink() {
        var users = realm.admin().users();
        var alice = users.search("alice").get(0);
        users.get(alice.getId()).executeActionsEmail(List.of("UPDATE_PASSWORD"));

        Mail received = mail.awaitMail();
        assertEquals(List.of("alice@example.test"), received.to());
        received.link("action-token");   // fails when the mail has no such link
    }

    static class MailRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.users(UserBuilder.create("alice")
                    .name("Alice", "Example").email("alice@example.test").password("password"));
        }
    }
}
