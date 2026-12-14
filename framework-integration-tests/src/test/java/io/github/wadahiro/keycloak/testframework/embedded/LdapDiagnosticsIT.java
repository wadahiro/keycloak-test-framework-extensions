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
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;

import com.unboundid.ldap.sdk.Entry;

import io.github.wadahiro.keycloak.testframework.diagnostics.KeycloakDiagnostics;
import io.github.wadahiro.keycloak.testframework.ldap.InjectLdapTestServer;
import io.github.wadahiro.keycloak.testframework.ldap.LdapTestServer;

/** The LDIF dump of the in-memory directory is part of a test's diagnostics bundle, passwords masked. */
@KeycloakIntegrationTest
@KeycloakDiagnostics
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class LdapDiagnosticsIT {
    static final Path BUNDLE = Path.of("target", "diagnostics-it", "LdapDiagnosticsIT", "addsAnEntry", "ldap");

    @InjectLdapTestServer
    LdapTestServer ldap;

    // Not @BeforeAll: when the Framework restarts the embedded server for this class (a different provider set), Quarkus
    // restores the system properties to what they were when the previous server started and drops these.
    @BeforeEach
    void alwaysWriteABundle() {
        System.setProperty("kctf.diagnostics", "always");
        System.setProperty("kctf.diagnostics.output.dir", "target/diagnostics-it");
    }

    @AfterAll
    static void reset() {
        System.clearProperty("kctf.diagnostics");
        System.clearProperty("kctf.diagnostics.output.dir");
    }

    @Test
    @Order(1)
    void addsAnEntry() throws Exception {
        if (!ldap.directory().entryExists(ldap.getBaseDn())) {
            ldap.directory().add("dn: " + ldap.getBaseDn(), "objectClass: top", "objectClass: domain", "dc: example");
        }
        ldap.directory().add("dn: ou=people," + ldap.getBaseDn(), "objectClass: organizationalUnit", "ou: people");
        ldap.directory().add(new Entry("uid=zed,ou=people," + ldap.getBaseDn(),
                new com.unboundid.ldap.sdk.Attribute("objectClass", "top", "person", "organizationalPerson", "inetOrgPerson"),
                new com.unboundid.ldap.sdk.Attribute("uid", "zed"), new com.unboundid.ldap.sdk.Attribute("cn", "Zed"),
                new com.unboundid.ldap.sdk.Attribute("sn", "Zed"), new com.unboundid.ldap.sdk.Attribute("userPassword", "zed-secret-1")));
    }

    @Test
    @Order(2)
    void theBundleHoldsTheDirectoryOfTheTestBefore() throws Exception {
        Path[] dumps = Files.list(BUNDLE).toArray(Path[]::new);
        assertEquals(1, dumps.length);
        String ldif = Files.readString(dumps[0]);
        assertTrue(ldif.contains("uid=zed"), ldif);
        assertFalse(ldif.contains("zed-secret-1"), "passwords are masked:\n" + ldif);
    }
}
