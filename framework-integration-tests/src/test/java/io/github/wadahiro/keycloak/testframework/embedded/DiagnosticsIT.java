package io.github.wadahiro.keycloak.testframework.embedded;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.realm.UserBuilder;

import io.github.wadahiro.keycloak.testframework.diagnostics.KeycloakDiagnostics;
import io.github.wadahiro.keycloak.testframework.mail.InjectMailInbox;
import io.github.wadahiro.keycloak.testframework.mail.MailInbox;

/**
 * The diagnostics bundle of a test, taken from a real server. The mode is "always" so that a passing test writes a
 * bundle too; the failure detection itself is covered by the extension's own tests.
 */
@KeycloakIntegrationTest
@KeycloakDiagnostics
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class DiagnosticsIT {
    static final Path BUNDLE = Path.of("target", "diagnostics-it", "DiagnosticsIT", "sendsAMail");

    @InjectRealm(config = DiagnosticsRealm.class)
    ManagedRealm realm;

    @org.keycloak.testframework.annotations.InjectClient
    org.keycloak.testframework.realm.ManagedClient injectedClient;

    static volatile String injectedClientId;

    @InjectMailInbox
    MailInbox mail;

    // Not @BeforeAll: when the Framework restarts the embedded server for this class (a different provider set), Quarkus
    // restores the system properties to what they were when the previous server started and drops these.
    @BeforeEach
    void alwaysWriteABundle() {
        System.setProperty("kctf.diagnostics", "always");
        System.setProperty("kctf.diagnostics.realm", "true");
        System.setProperty("kctf.diagnostics.output.dir", "target/diagnostics-it");
    }

    @AfterAll
    static void reset() {
        System.clearProperty("kctf.diagnostics");
        System.clearProperty("kctf.diagnostics.realm");
        System.clearProperty("kctf.diagnostics.output.dir");
    }

    @Test
    @Order(1)
    void sendsAMail() {
        injectedClientId = injectedClient.getClientId();
        String userId = realm.admin().users().search("bob").get(0).getId();
        realm.admin().users().get(userId).sendVerifyEmail();
        org.keycloak.representations.idm.GroupRepresentation staff = new org.keycloak.representations.idm.GroupRepresentation();
        staff.setName("staff");
        String groupId;
        try (jakarta.ws.rs.core.Response created = realm.admin().groups().add(staff)) {
            groupId = org.keycloak.testframework.util.ApiUtil.getCreatedId(created);
        }
        realm.admin().users().get(userId).joinGroup(groupId);
        assertEquals(1, mail.awaitMails(1, MailInbox.DEFAULT_TIMEOUT).size());
    }

    @Test
    @Order(2)
    void theBundleHoldsTheEvidenceOfTheTestBefore() throws Exception {
        assertTrue(Files.isRegularFile(BUNDLE.resolve("index.html")), "a summary page");
        String mailText = Files.readString(BUNDLE.resolve("mail").resolve("01.txt"));
        assertTrue(mailText.contains("bob@example.test"), "the inbox as it was before the snapshot restore:\n" + mailText);
        String usersAtFirst = Files.readString(BUNDLE.resolve("realm").resolve(realm.getName()).resolve("users.json"));
        assertTrue(usersAtFirst.contains("\"bob\""), usersAtFirst);
        Path realmDir = BUNDLE.resolve("realm").resolve(realm.getName());
        for (String json : new String[] {"realm", "clients", "groups", "users", "events", "client-session-stats"}) {
            new com.fasterxml.jackson.databind.ObjectMapper().readTree(realmDir.resolve(json + ".json").toFile()); // valid JSON
        }
        String groups = Files.readString(realmDir.resolve("groups.json"));
        assertTrue(groups.contains("/staff") && groups.contains("\"bob\""), "the group and its member:\n" + groups);
        String users = Files.readString(realmDir.resolve("users.json"));
        assertTrue(users.contains("/staff"), "the user's groups");
        assertTrue(users.contains("declared by the realm configuration"), "why the user is there");
        assertTrue(groups.contains("created after the realm was set up"), "the group the test created");
        String clients = Files.readString(realmDir.resolve("clients.json"));
        assertTrue(clients.contains(injectedClientId) && clients.contains("injected as a ManagedClient"), "the client the test injected:\n" + clients);
        assertFalse(clients.contains("security-admin-console"), "Keycloak's own clients are left out");
        com.fasterxml.jackson.databind.JsonNode export = new com.fasterxml.jackson.databind.ObjectMapper().readTree(realmDir.resolve("realm.json").toFile());
        assertFalse(export.has("clients"), "clients are in clients.json, narrowed");
        assertTrue(Files.size(realmDir.resolve("realm.json")) < 40_000, "the built-in flows, scopes and roles are left out");
        assertTrue(Files.readString(realmDir.resolve("scope.txt")).contains("related to the test"));
        assertFalse(Files.readString(BUNDLE.resolve("realm").resolve(realm.getName()).resolve("clients.json")).matches("(?s).*\"secret\"\\s*:\\s*\"(?!\\*\\*\\*)[^\"]+\".*"),
                "client secrets are masked");
        Path log = Files.exists(BUNDLE.resolve("server.log")) ? BUNDLE.resolve("server.log") : BUNDLE.resolve("jvm.log");
        assertTrue(Files.isRegularFile(log), "the Keycloak log of the test; files: " + java.util.Arrays.toString(BUNDLE.toFile().list()));
        // The log holds only what the server wrote during the test, which may be nothing; a server's whole log is never copied.
        assertTrue(Files.size(log) < 1_000_000, "only this test's part of the log");
        assertTrue(Files.readString(BUNDLE.getParent().getParent().resolve("index.html")).contains("sendsAMail"), "the root index lists it");
    }

    static class DiagnosticsRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.users(UserBuilder.create("bob").name("Bob", "Example").email("bob@example.test").password("bob-password"));
        }
    }
}
