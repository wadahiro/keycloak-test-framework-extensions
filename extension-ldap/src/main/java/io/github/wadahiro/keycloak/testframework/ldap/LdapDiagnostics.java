package io.github.wadahiro.keycloak.testframework.ldap;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import com.unboundid.ldap.sdk.LDAPException;
import com.unboundid.ldif.LDIFWriter;

import io.github.wadahiro.keycloak.testframework.diagnostics.DiagnosticsBundle;
import io.github.wadahiro.keycloak.testframework.diagnostics.DiagnosticsContext;
import io.github.wadahiro.keycloak.testframework.diagnostics.DiagnosticsSource;

/**
 * Adds an LDIF dump of every in-memory LDAP server the test uses to a failed test's diagnostics bundle (when the
 * diagnostics module is present). It is taken before a snapshot restore, so it is the directory the test failed against.
 */
public final class LdapDiagnostics implements DiagnosticsSource {
    @Override public String id() { return "ldap"; }

    @Override
    public void collect(DiagnosticsContext context, Object begun, DiagnosticsBundle bundle) throws LDAPException, java.io.IOException {
        List<LdapTestServer> servers = context.instances(LdapTestServer.class);
        int number = 0;
        for (LdapTestServer server : servers) {
            number++;
            ByteArrayOutputStream ldif = new ByteArrayOutputStream();
            LDIFWriter writer = new LDIFWriter(ldif);
            // without generated attributes and the change log, so the dump is the data and not the server's bookkeeping
            int entries = server.directory().exportToLDIF(writer, true, true, true);
            writer.flush();
            bundle.text(String.format("ldap/%02d-%s.ldif", number, fileName(server.getBaseDn())),
                    "# " + entries + " entries under " + server.getBaseDn() + "\n" + ldif.toString(StandardCharsets.UTF_8));
        }
    }

    private static String fileName(String dn) {
        return dn.replaceAll("[^A-Za-z0-9._-]+", "_");
    }
}
