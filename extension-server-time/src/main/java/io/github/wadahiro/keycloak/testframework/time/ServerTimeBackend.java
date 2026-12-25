package io.github.wadahiro.keycloak.testframework.time;

/** Implemented by the {@code KeycloakServer} of a runtime adapter whose server runs outside the test JVM. */
public interface ServerTimeBackend {
    void setTimeOffset(int seconds);

    void runScheduledTask(String name);

    boolean isRunning();
}
