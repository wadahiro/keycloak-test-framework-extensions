package io.github.wadahiro.keycloak.testframework.snapshot.embedded;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import io.github.wadahiro.keycloak.testframework.snapshot.Snapshot;
import io.github.wadahiro.keycloak.testframework.snapshot.SnapshotParticipant;
import io.github.wadahiro.keycloak.testframework.snapshot.control.GateOps;
import io.github.wadahiro.keycloak.testframework.snapshot.control.LocalGate;
import io.github.wadahiro.keycloak.testframework.snapshot.control.SharedGate;
import io.github.wadahiro.keycloak.testframework.snapshot.control.SnapshotControl;
import io.github.wadahiro.keycloak.testframework.snapshot.control.VertxHttpGate;
import org.keycloak.testframework.injection.ManagedTestResource;
import org.keycloak.testframework.server.KeycloakServer;

/** Snapshot of the Keycloak that the Framework's embedded server runs in the test JVM. */
final class EmbeddedSnapshot extends ManagedTestResource implements AutoCloseable, Snapshot {
    private static final java.util.Map<Object, GateOps> GATES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private final KeycloakServer server;
    private final List<SnapshotParticipant> participants = new ArrayList<>();
    private SnapshotControl control;
    private boolean captured;
    private boolean closed;
    private double lastRestoreMillis;

    EmbeddedSnapshot(KeycloakServer server) {
        this.server = server;
        try {
            control().gateScheduledTasks(); // before the first test, so no task has run outside the gate
        } catch (Exception failure) {
            throw new IllegalStateException("Unable to gate the embedded Keycloak's scheduled tasks", failure);
        }
    }

    @Override public synchronized void capture() {
        checkOpen();
        for (SnapshotParticipant participant : participants) participant.capture();
        try {
            if (control != null) control.release();
            control = null;
            captured = false;
            control = control();
            control.capture();
            captured = true;
        } catch (Exception failure) {
            throw new IllegalStateException("Unable to capture the embedded Keycloak snapshot", failure);
        }
    }

    @Override public synchronized void restore() {
        checkOpen();
        if (!captured) throw new IllegalStateException("No H2 baseline has been captured");
        long started = System.nanoTime();
        for (SnapshotParticipant participant : participants) participant.restore();
        try {
            control.restore();
        } catch (Exception failure) {
            throw new IllegalStateException("Unable to restore the embedded Keycloak snapshot", failure);
        }
        lastRestoreMillis = (System.nanoTime() - started) / 1e6;
    }

    @Override public synchronized double getLastRestoreMillis() { return lastRestoreMillis; }

    synchronized void addParticipant(SnapshotParticipant participant) {
        checkOpen();
        if (participants.contains(participant)) return;
        if (captured) throw new IllegalStateException("Snapshot participants must be registered before first capture");
        participants.add(participant);
    }

    @Override public synchronized void runCleanup() { if (captured) restore(); }
    @Override public void dirty() { throw new UnsupportedOperationException("Use capture() to replace the H2 baseline"); }

    private void checkOpen() { if (closed) throw new IllegalStateException("H2 snapshot is closed"); }

    @Override public synchronized void close() {
        if (closed) return;
        try {
            if (captured) restore();
            if (control != null) control.release();
        } finally {
            closed = true;
            captured = false;
            control = null;
        }
    }

    /** The running application is a private field of the Framework's server, so it is read each time. */
    private SnapshotControl control() throws Exception {
        Object keycloak = field(server, "keycloak");
        if (keycloak == null) throw new IllegalStateException("The embedded Keycloak server is not running");
        Object application = field(keycloak, "application");
        // The gated timer provider (see TimerGateSupplier) shares its static gate with the HTTP route, so tasks are held
        // from the moment they are registered. If the provider is not deployed, fall back to a gate of our own and
        // gate the tasks after the fact.
        ClassLoader loader = (ClassLoader) application.getClass().getMethod("getClassLoader").invoke(application);
        boolean timerProvider = true;
        GateOps candidate;
        try {
            candidate = new SharedGate(loader.loadClass("io.github.wadahiro.keycloak.testframework.snapshot.timer.RequestGate"));
        } catch (ClassNotFoundException notDeployed) {
            timerProvider = false;
            candidate = new LocalGate();
        }
        GateOps created = candidate;
        GateOps shared = GATES.computeIfAbsent(application, app -> {
            try {
                VertxHttpGate.install(app, created);
            } catch (Exception failure) {
                throw new IllegalStateException("Unable to install the HTTP gate in the embedded Keycloak", failure);
            }
            return created;
        });
        SnapshotControl control = new SnapshotControl(application, shared, false);
        return timerProvider ? control : control.wrapScheduledTasks();
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        for (Class<?> type = owner.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field f = type.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(owner);
            } catch (NoSuchFieldException next) {
                // look in the superclass
            }
        }
        throw new NoSuchFieldException(name + " in " + owner.getClass().getName());
    }
}
