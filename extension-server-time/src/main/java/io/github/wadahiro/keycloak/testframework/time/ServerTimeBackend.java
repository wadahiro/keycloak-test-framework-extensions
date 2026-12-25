package io.github.wadahiro.keycloak.testframework.time;

/**
 * Internal interface between {@link ServerTime} and the runtime adapters: implemented by the {@code KeycloakServer} of
 * an adapter whose server runs outside the test JVM. Tests use {@link ServerTime}. This interface is not part of the
 * public API and may change in any release.
 */
public interface ServerTimeBackend {
    /** Moves the server's clock this many seconds from the real time. */
    void setTimeOffset(int seconds);

    /** Runs the named task of the server's timer and waits for it. */
    void runScheduledTask(String name);

    /** Whether the server can still be reached, so that its clock needs to be reset. */
    boolean isRunning();
}
