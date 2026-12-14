package io.github.wadahiro.keycloak.testframework.admin;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.jboss.logging.Logger;

import jakarta.ws.rs.client.ClientRequestContext;
import jakarta.ws.rs.client.ClientResponseContext;
import jakarta.ws.rs.client.ClientResponseFilter;

/**
 * Explains the one failure this module cannot prevent: a server refusing a field that {@link FieldCompatibility} does
 * not list yet. The response itself is passed on unchanged.
 */
final class CompatResponseHint implements ClientResponseFilter {
    private static final Logger LOG = Logger.getLogger(CompatResponseHint.class);

    @Override
    public void filter(ClientRequestContext request, ClientResponseContext response) throws IOException {
        if (response.getStatus() != 400 || !response.hasEntity()) return;
        byte[] body = response.getEntityStream().readAllBytes();
        response.setEntityStream(new ByteArrayInputStream(body));
        String text = new String(body, StandardCharsets.UTF_8);
        if (text.contains("Unrecognized field")) {
            LOG.warnf("%s %s was refused because the Keycloak server does not know a field the admin client sent. "
                    + "Add a rule for it to FieldCompatibility (keycloak-test-framework-admin-compat). Server said: %s",
                    request.getMethod(), request.getUri(), text);
        }
    }
}
