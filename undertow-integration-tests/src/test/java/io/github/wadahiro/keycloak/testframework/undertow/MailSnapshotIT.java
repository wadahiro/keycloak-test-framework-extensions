package io.github.wadahiro.keycloak.testframework.undertow;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;

import io.github.wadahiro.keycloak.testframework.mail.InjectMailInbox;
import io.github.wadahiro.keycloak.testframework.mail.MailInbox;
import io.github.wadahiro.keycloak.testframework.snapshot.InjectSnapshot;
import io.github.wadahiro.keycloak.testframework.snapshot.Snapshot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** An explicit snapshot restore empties the mailbox, together with the database baseline. */
@KeycloakIntegrationTest
public class MailSnapshotIT {
    @InjectRealm(config = MailPasswordResetIT.ResetRealm.class)
    ManagedRealm realm;

    @InjectSnapshot
    Snapshot snapshot;

    @InjectMailInbox
    MailInbox mail;

    @Test
    void snapshotRestoreEmptiesTheMailbox() {
        // The admin API answers after Keycloak has committed, so no transaction is open when the snapshot is restored.
        String userId = realm.admin().users().search("alice").get(0).getId();
        realm.admin().users().get(userId).executeActionsEmail(List.of("UPDATE_PASSWORD"));
        assertEquals(1, mail.awaitMails(1, MailInbox.DEFAULT_TIMEOUT).size());

        snapshot.restore();

        assertTrue(mail.messages().isEmpty(), "Mail survived the snapshot restore");
    }
}
