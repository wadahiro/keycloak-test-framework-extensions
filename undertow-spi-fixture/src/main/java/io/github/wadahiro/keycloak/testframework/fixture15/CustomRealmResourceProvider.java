package io.github.wadahiro.keycloak.testframework.fixture15;

import javax.ws.rs.GET;
import javax.ws.rs.Path;
import javax.ws.rs.Produces;
import javax.ws.rs.QueryParam;
import javax.ws.rs.core.MediaType;
import org.keycloak.events.EventListenerProvider;
import org.keycloak.models.KeycloakSession;
import org.keycloak.services.resource.RealmResourceProvider;

public final class CustomRealmResourceProvider implements RealmResourceProvider {
    private final KeycloakSession session;
    private final String greeting;

    CustomRealmResourceProvider(KeycloakSession session, String greeting) {
        this.session = session;
        this.greeting = greeting;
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
        return "custom-undertow-spi-loaded";
    }

    @GET
    @Path("config")
    @Produces(MediaType.TEXT_PLAIN)
    public String config() {
        return greeting;
    }

    /** A provider of the SPI the dependency defines itself. */
    @GET
    @Path("custom-spi")
    @Produces(MediaType.TEXT_PLAIN)
    public String customSpi() {
        return session.getProvider(FixtureSpi.FixtureProvider.class).describe();
    }

    /** Which factory serves the built-in {@code jboss-logging} event listener id, and the events the override recorded. */
    @GET
    @Path("event-listener")
    @Produces(MediaType.TEXT_PLAIN)
    public String eventListener() {
        var factory = session.getKeycloakSessionFactory().getProviderFactory(EventListenerProvider.class, "jboss-logging");
        return "factory=" + factory.getClass().getName() + "\n"
                + "events=" + String.join(",", OverridingEventListenerProviderFactory.EVENTS) + "\n";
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
