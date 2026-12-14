package io.github.wadahiro.keycloak.testframework.admin;

import java.io.IOException;
import java.net.URI;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jboss.logging.Logger;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.annotation.Priority;
import jakarta.ws.rs.client.ClientRequestContext;
import jakarta.ws.rs.client.ClientRequestFilter;

/**
 * Removes the fields an older server would reject (see {@link FieldCompatibility}) from the bodies the admin client
 * sends. The server version is read once per server from {@code /admin/serverinfo} with the request's own token and client
 * (so its TLS settings apply); if it cannot be read the request goes out unchanged, which is what happens without this filter, and a
 * warning says so.
 */
// Last in the chain: the admin client's own filter adds the bearer token, which the version lookup needs.
@Priority(Integer.MAX_VALUE)
final class CompatRequestFilter implements ClientRequestFilter {
    private static final Logger LOG = Logger.getLogger(CompatRequestFilter.class);
    private static final int UNKNOWN = -1;

    private final Map<String, Integer> majorByServer = new ConcurrentHashMap<>();

    @Override
    public void filter(ClientRequestContext request) {
        Object entity = request.getEntity();
        if (entity == null || !needsCheck(entity)) return;
        int major = serverMajor(request);
        if (major == UNKNOWN) return;
        Object adapted = FieldCompatibility.forServer(entity, major);
        if (adapted != entity) request.setEntity(adapted, request.getEntityAnnotations(), request.getMediaType());
    }

    private static boolean needsCheck(Object entity) {
        if (entity instanceof Collection<?> items) return items.stream().anyMatch(CompatRequestFilter::needsCheck);
        return entity != null && FieldCompatibility.mentions(entity.getClass().getName());
    }

    private int serverMajor(ClientRequestContext request) {
        URI uri = request.getUri();
        String path = uri.getPath();
        int admin = path.indexOf("/admin/");
        if (admin < 0) return UNKNOWN;
        String serverInfo = uri.getScheme() + "://" + uri.getRawAuthority() + path.substring(0, admin) + "/admin/serverinfo";
        Integer known = majorByServer.get(serverInfo);
        if (known != null) return known;
        int major = readMajor(request, serverInfo);
        // A failed lookup is not remembered: the next request tries again.
        if (major != UNKNOWN) majorByServer.put(serverInfo, major);
        return major;
    }

    /** Asks the server through the request's own client, so its TLS settings apply. */
    private static int readMajor(ClientRequestContext request, String url) {
        try {
            // The bearer token is added to the target of each admin call, not to the client, so it is passed on by hand.
            var call = request.getClient().target(url).request();
            String authorization = request.getHeaderString("Authorization");
            if (authorization != null) call = call.header("Authorization", authorization);
            JsonNode version = new ObjectMapper().readTree(call.get(String.class)).path("systemInfo").path("version");
            if (!version.isTextual()) throw new IOException("no systemInfo.version in the answer");
            return Integer.parseInt(version.asText().split("\\.")[0]);
        } catch (IOException | RuntimeException e) {
            LOG.warnf("Could not read the Keycloak version from %s (%s); the admin client's requests are sent unchanged, "
                    + "so fields an older server does not know may be refused", url, e.toString());
            return UNKNOWN;
        }
    }
}
