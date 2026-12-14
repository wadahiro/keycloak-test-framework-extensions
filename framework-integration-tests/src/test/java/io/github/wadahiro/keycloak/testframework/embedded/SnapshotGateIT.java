package io.github.wadahiro.keycloak.testframework.embedded;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;

import io.github.wadahiro.keycloak.testframework.snapshot.InjectSnapshot;
import io.github.wadahiro.keycloak.testframework.snapshot.Snapshot;
import io.github.wadahiro.keycloak.testframework.snapshot.control.GateOps;

/** While a snapshot is captured or restored, the embedded server holds HTTP requests at the gate. */
@KeycloakIntegrationTest
class SnapshotGateIT {
    @InjectRealm ManagedRealm realm;
    @InjectSnapshot Snapshot snapshot;

    @Test
    void requestsWaitWhileTheGateIsExclusive() throws Exception {
        snapshot.capture();
        GateOps gate = gateOf(snapshot);
        var request = HttpRequest.newBuilder(URI.create(realm.getBaseUrl() + "/.well-known/openid-configuration")).GET().build();
        var client = HttpClient.newHttpClient();

        assertEquals(200, client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode());

        gate.beginExclusive();
        CompletableFuture<HttpResponse<Void>> held;
        try {
            held = client.sendAsync(request, HttpResponse.BodyHandlers.discarding());
            Thread.sleep(1500);
            assertFalse(held.isDone(), "the request should wait at the gate");
        } finally {
            gate.endExclusive();
        }
        assertEquals(200, held.get(20, TimeUnit.SECONDS).statusCode());
        assertTrue(held.isDone());
    }

    @Test
    void scheduledTasksWaitWhileTheGateIsExclusive() throws Exception {
        snapshot.capture();
        java.util.concurrent.atomic.AtomicInteger runs = new java.util.concurrent.atomic.AtomicInteger();
        schedule(field(snapshot, "control"), () -> runs.incrementAndGet(), 100, "gate-test-task");
        GateOps gate = gateOf(snapshot);

        Thread.sleep(500);
        assertTrue(runs.get() > 0, "the task should run while the gate is open");

        gate.beginExclusive();
        int before;
        try {
            Thread.sleep(300); // a run that was already in flight has finished
            before = runs.get();
            Thread.sleep(1000);
            assertEquals(before, runs.get(), "the task should wait at the gate");
        } finally {
            gate.endExclusive();
        }
        long deadline = System.currentTimeMillis() + 5000;
        while (runs.get() == before && System.currentTimeMillis() < deadline) Thread.sleep(50);
        assertTrue(runs.get() > before, "the task should run again once the gate is open");
    }

    /** Registers a task with Keycloak's timer, reached through the snapshot control's session factory. */
    private static void schedule(Object control, Runnable task, long intervalMillis, String name) throws Exception {
        var sessionFactoryMethod = control.getClass().getDeclaredMethod("sessionFactory");
        sessionFactoryMethod.setAccessible(true);
        Object sessionFactory = sessionFactoryMethod.invoke(control);
        Class<?> timerClass = sessionFactory.getClass().getClassLoader().loadClass("org.keycloak.timer.TimerProvider");
        Object session = sessionFactory.getClass().getMethod("create").invoke(sessionFactory);
        try {
            Object timer = session.getClass().getMethod("getProvider", Class.class).invoke(session, timerClass);
            assertTrue(timer.getClass().getName().contains("GatedTimerFactory"),
                    "the embedded server should run the gated timer provider, got " + timer.getClass().getName());
            timerClass.getMethod("schedule", Runnable.class, long.class, long.class, String.class)
                    .invoke(timer, task, intervalMillis, intervalMillis, name);
        } finally {
            session.getClass().getMethod("close").invoke(session);
        }
    }

    private static GateOps gateOf(Snapshot snapshot) throws Exception {
        Object control = field(snapshot, "control");
        return (GateOps) field(control, "requestGate");
    }

    private static Object field(Object owner, String name) throws Exception {
        Field f = owner.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(owner);
    }
}
