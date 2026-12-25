package io.github.wadahiro.keycloak.testframework.fixture;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;
import org.keycloak.models.KeycloakSession;
import org.keycloak.services.resource.RealmResourceProvider;

public final class CustomRealmResourceProvider implements RealmResourceProvider {
    private final KeycloakSession session;

    CustomRealmResourceProvider(KeycloakSession session) {
        this.session = session;
    }

    @Override
    public Object getResource() {
        return this;
    }

    @Override
    public void close() {
    }

    @GET
    @Path("status")
    @Produces(MediaType.TEXT_PLAIN)
    public String status() {
        return "custom-quarkus-spi-loaded";
    }

    /** The provider Keycloak selected for a test SPI with several factories of equal order. */
    @GET
    @Path("greeting")
    @Produces(MediaType.TEXT_PLAIN)
    public String greeting() {
        GreetingProvider provider = session.getProvider(GreetingProvider.class);
        return provider == null ? "none" : provider.greet();
    }

    private static final java.time.Clock HELD_CLOCK = java.time.Clock.systemUTC();

    /** Each way a provider can read the current time, in epoch milliseconds, and Keycloak's own time. */
    @GET
    @Path("clock")
    @Produces(MediaType.TEXT_PLAIN)
    public String clock() {
        java.util.function.Supplier<java.time.Instant> reference = java.time.Instant::now;
        return "zoned=" + java.time.ZonedDateTime.now().toInstant().toEpochMilli() + "\n"
                + "instant=" + java.time.Instant.now().toEpochMilli() + "\n"
                + "local-date-time=" + java.time.LocalDateTime.now().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli() + "\n"
                + "date=" + new java.util.Date().getTime() + "\n"
                + "calendar=" + java.util.Calendar.getInstance().getTimeInMillis() + "\n"
                + "millis=" + System.currentTimeMillis() + "\n"
                + "method-reference=" + reference.get().toEpochMilli() + "\n"
                + "held-clock=" + HELD_CLOCK.millis() + "\n"
                + "keycloak-time=" + org.keycloak.common.util.Time.currentTimeMillis() + "\n";
    }

    /** What a provider sees of the request: the client address, one request header and the request's base URI. */
    @GET
    @Path("request")
    @Produces(MediaType.TEXT_PLAIN)
    public String request(@QueryParam("header") String header) {
        var context = session.getContext();
        String value = header == null ? null : context.getRequestHeaders().getHeaderString(header);
        return "remote-address=" + context.getConnection().getRemoteAddr() + "\n"
                + "header=" + (value == null ? "" : value) + "\n"
                + "base-uri=" + context.getUri().getBaseUri() + "\n";
    }
}
