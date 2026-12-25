package io.github.wadahiro.keycloak.testframework.time;

import java.lang.reflect.Field;

import io.github.wadahiro.keycloak.testframework.snapshot.control.LocalGate;
import io.github.wadahiro.keycloak.testframework.snapshot.control.SnapshotControl;
import org.keycloak.testframework.server.KeycloakServer;

/** Time control for the Keycloak that the Framework's embedded server runs in the test JVM. */
final class EmbeddedServerTime implements ServerTimeBackend {
    private final KeycloakServer server;

    EmbeddedServerTime(KeycloakServer server) { this.server = server; }

    @Override public void setTimeOffset(int seconds) {
        try {
            control().setTimeOffset(seconds);
        } catch (Exception failure) {
            throw new IllegalStateException("Unable to set the time offset of the embedded Keycloak", failure);
        }
    }

    @Override public void runScheduledTask(String name) {
        try {
            control().runScheduledTask(name);
        } catch (Exception failure) {
            throw new IllegalStateException("Unable to run the scheduled task " + name + ": " + failure.getMessage(), failure);
        }
    }

    @Override public boolean isRunning() { return true; }

    /** The running application is a private field of the Framework's server, so it is read each time. */
    private SnapshotControl control() throws Exception {
        Object keycloak = field(server, "keycloak");
        if (keycloak == null) throw new IllegalStateException("The embedded Keycloak server is not running");
        // Time operations do not pass through the gate, so none has to be installed.
        return new SnapshotControl(field(keycloak, "application"), new LocalGate(), false);
    }

    private static Object field(Object target, String name) throws Exception {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField(name);
                field.setAccessible(true);
                return field.get(target);
            } catch (NoSuchFieldException inParent) {
                // look in the parent class
            }
        }
        throw new NoSuchFieldException(target.getClass().getName() + "." + name);
    }
}
