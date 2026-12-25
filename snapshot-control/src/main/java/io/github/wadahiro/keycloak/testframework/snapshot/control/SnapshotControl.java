package io.github.wadahiro.keycloak.testframework.snapshot.control;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import io.github.wadahiro.keycloak.testframework.infinispan.InfinispanClock;


/**
 * Captures and restores the H2 database and the Keycloak caches inside a bootstrapped Quarkus application (a
 * {@code RunningQuarkusApplication}, reached by reflection). Every operation runs under the gate, so no HTTP request or,
 * when the timer gate is on, scheduled task is in flight.
 */
public final class SnapshotControl implements AutoCloseable {
    private static final String[] CACHES = {"realms", "realmRevisions", "users", "userRevisions", "authorization",
            "authorizationRevisions", "sessions", "clientSessions", "offlineSessions", "offlineClientSessions",
            "loginFailures", "authenticationSessions", "actionTokens", "keys"};

    private final Object application;
    private final ClassLoader appClassLoader;
    private final GateOps requestGate;
    private final boolean timerGateEnabled;
    private boolean wrapScheduledTasks;
    private H2DataSnapshot database;
    private Map<String, byte[]> sessionCaches;

    /**
     * @param application the {@code RunningQuarkusApplication}
     * @param requestGate the barrier shared with the HTTP route (and the timer gate, if any)
     * @param timerGateEnabled whether Keycloak's timer is the snapshot-gated one, which is then checked
     */
    public SnapshotControl(Object application, GateOps requestGate, boolean timerGateEnabled) throws ReflectiveOperationException {
        this.application = Objects.requireNonNull(application);
        this.appClassLoader = (ClassLoader) application.getClass().getMethod("getClassLoader").invoke(application);
        this.requestGate = Objects.requireNonNull(requestGate);
        this.timerGateEnabled = timerGateEnabled;
    }

    /**
     * Holds Keycloak's scheduled tasks at the gate without a timer provider inside the server: before each operation
     * every task that is not yet gated is cancelled and scheduled again wrapped in the gate. Needs Keycloak 26's timer API.
     */
    public SnapshotControl wrapScheduledTasks() {
        this.wrapScheduledTasks = true;
        return this;
    }

    public synchronized void capture() throws Exception {
        gateScheduledTasks();
        requestGate.exclusive(() -> {
            captureExclusive();
            return null;
        });
    }

    private void captureExclusive() throws Exception {
        if (database != null) throw new IllegalStateException("Only one snapshot owner is supported");
        Object sessionFactory = sessionFactory();
        Class<?> jpaProviderClass = appClassLoader.loadClass("org.keycloak.connections.jpa.JpaConnectionProvider");
        Object jpaFactory = invoke(sessionFactory, "getProviderFactory", jpaProviderClass);
        Connection connection = (Connection) invoke(jpaFactory, "getConnection");
        try {
            database = new H2DataSnapshot(connection);
            sessionCaches = captureSessionCaches(sessionFactory);
        } catch (Exception failure) {
            if (database != null) database.close(); else connection.close();
            database = null;
            throw failure;
        }
    }

    public synchronized void restore() throws Exception {
        gateScheduledTasks();
        requestGate.exclusive(() -> {
            restoreExclusive();
            return null;
        });
    }

    private void restoreExclusive() throws Exception {
        if (database == null) throw new IllegalStateException("No H2 snapshot has been captured");
        database.restore();
        Object sessionFactory = sessionFactory();
        clearCaches(sessionFactory);
        restoreSessionCaches(sessionFactory, sessionCaches);
    }

    public synchronized void release() {
        try {
            requestGate.exclusive(() -> {
                releaseExclusive();
                return null;
            });
        } catch (Exception failure) {
            throw new IllegalStateException("Unable to release H2 snapshot", failure);
        }
    }

    private void releaseExclusive() {
        if (database == null) throw new IllegalStateException("No H2 snapshot has been captured");
        database.close();
        database = null;
        sessionCaches = null;
    }

    /**
     * Gates the scheduled tasks now. Call it as soon as the server is up, so no task runs outside the gate; the
     * operations repeat it for tasks scheduled later. When it wraps a task it also waits for a run that was already
     * in progress, which the gate cannot see.
     */
    public void gateScheduledTasks() throws Exception {
        if (!wrapScheduledTasks) return;
        boolean changed = false;
        Object sessionFactory = sessionFactory();
        Class<?> timerClass = appClassLoader.loadClass("org.keycloak.timer.TimerProvider");
        Object session = invoke(sessionFactory, "create");
        try {
            Object timer = invoke(session, "getProvider", timerClass);
            Map<?, ?> tasks = new LinkedHashMap<>((Map<?, ?>) invoke(timer, "getTasks"));
            Method schedule = timer.getClass().getMethod("schedule", Runnable.class, long.class, long.class, String.class);
            for (Map.Entry<?, ?> task : tasks.entrySet()) {
                Runnable runnable = (Runnable) invoke(task.getValue(), "getRunnable");
                long interval = (Long) invoke(task.getValue(), "getIntervalMillis");
                if (runnable instanceof GatedTask || interval <= 0) continue;
                invoke(timer, "cancelTask", task.getKey());
                schedule.invoke(timer, new GatedTask(requestGate, runnable), interval, interval, task.getKey());
                changed = true;
            }
        } finally {
            invoke(session, "close");
        }
        if (changed) awaitIdleTimerThreads();
    }

    /** A cancelled task that is running keeps running; java.util.Timer threads are named Timer-N, and idle ones wait. */
    private static void awaitIdleTimerThreads() throws InterruptedException {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
        while (System.nanoTime() < deadline) {
            boolean running = false;
            for (Thread thread : Thread.getAllStackTraces().keySet()) {
                if (thread.getName().startsWith("Timer-") && thread.getState() == Thread.State.RUNNABLE) running = true;
            }
            if (!running) return;
            Thread.sleep(20);
        }
    }

    /** A scheduled task that runs inside the gate, so a snapshot waits for it and it waits for a snapshot. */
    private static final class GatedTask implements Runnable {
        private final GateOps gate;
        private final Runnable task;

        GatedTask(GateOps gate, Runnable task) { this.gate = gate; this.task = task; }

        @Override public void run() {
            gate.enter();
            try {
                task.run();
            } finally {
                gate.leave();
            }
        }
    }

    Object sessionFactory() throws Exception {
        Class<?> quarkusFactory = appClassLoader.loadClass(
                "org.keycloak.quarkus.runtime.integration.QuarkusKeycloakSessionFactory");
        try {
            // Newer Keycloak exposes the concrete factory as a CDI bean.
            return application.getClass().getMethod("instance", Class.class, java.lang.annotation.Annotation[].class)
                    .invoke(application, quarkusFactory, new java.lang.annotation.Annotation[0]);
        } catch (Exception unavailable) {
            // Keycloak 25 keeps the factory as a static singleton; newer releases expose it as a CDI bean.
            return quarkusFactory.getMethod("getInstance").invoke(null);
        }
    }

    private Map<String, byte[]> captureSessionCaches(Object sessionFactory) throws Exception {
        Class<?> providerClass = appClassLoader.loadClass("org.keycloak.connections.infinispan.InfinispanConnectionProvider");
        Object session = invoke(sessionFactory, "create");
        try {
            if (timerGateEnabled) {
                Class<?> timerClass = appClassLoader.loadClass("org.keycloak.timer.TimerProvider");
                Object timer = invoke(session, "getProvider", timerClass);
                if (timer == null || !timer.getClass().getName().startsWith("io.github.wadahiro.keycloak.testframework.snapshot.timer.GatedTimerFactory$")) {
                    throw new IllegalStateException("The snapshot-gated Keycloak TimerProvider is not active");
                }
            }
            Object provider = invoke(session, "getProvider", providerClass);
            Map<String, byte[]> result = new LinkedHashMap<>();
            for (String name : new String[] {"sessions", "clientSessions", "offlineSessions", "offlineClientSessions"}) {
                Object cache = invoke(provider, "getCache", name);
                Object marshaller = marshaller(cache);
                byte[] serialized = (byte[]) invoke(marshaller, "objectToByteBuffer", new HashMap<>((Map<?, ?>) cache));
                result.put(name, serialized);
            }
            return result;
        } finally {
            invoke(session, "close");
        }
    }

    @SuppressWarnings("unchecked")
    private void restoreSessionCaches(Object sessionFactory, Map<String, byte[]> cacheData) throws Exception {
        Class<?> providerClass = appClassLoader.loadClass("org.keycloak.connections.infinispan.InfinispanConnectionProvider");
        Object session = invoke(sessionFactory, "create");
        try {
            Object provider = invoke(session, "getProvider", providerClass);
            for (Map.Entry<String, byte[]> item : cacheData.entrySet()) {
                Object cache = invoke(provider, "getCache", item.getKey());
                Object entries = invoke(marshaller(cache), "objectFromByteBuffer", item.getValue());
                invoke(cache, "putAll", (Map<Object, Object>) entries);
            }
        } finally {
            invoke(session, "close");
        }
    }

    private void clearCaches(Object sessionFactory) throws Exception {
        Class<?> providerClass = appClassLoader.loadClass("org.keycloak.connections.infinispan.InfinispanConnectionProvider");
        Class<?> jpaProviderClass = appClassLoader.loadClass("org.keycloak.connections.jpa.JpaConnectionProvider");
        Object session = invoke(sessionFactory, "create");
        Object transaction = invoke(session, "getTransactionManager");
        try {
            invoke(transaction, "begin");
            Object jpa = invoke(session, "getProvider", jpaProviderClass);
            Object entityManager = invoke(jpa, "getEntityManager");
            Object entityManagerFactory = invoke(entityManager, "getEntityManagerFactory");
            Object cache = invoke(entityManagerFactory, "getCache");
            invoke(cache, "evictAll");
            Object infinispan = invoke(session, "getProvider", providerClass);
            for (String name : CACHES) {
                Object keycloakCache = cacheIfPresent(infinispan, name);
                if (keycloakCache != null) invoke(keycloakCache, "clear");
            }
            invoke(transaction, "commit");
        } catch (Exception | Error failure) {
            try { if ((boolean) invoke(transaction, "isActive")) invoke(transaction, "rollback"); }
            catch (Exception rollbackFailure) { failure.addSuppressed(rollbackFailure); }
            throw failure;
        } finally {
            invoke(session, "close");
        }
    }

    private Object marshaller(Object cache) throws Exception {
        Object advancedCache = invoke(cache, "getAdvancedCache");
        Object componentRegistry = invoke(advancedCache, "getComponentRegistry");
        return invoke(componentRegistry, "getCacheMarshaller");
    }

    private Object cacheIfPresent(Object provider, String name) throws Exception {
        try {
            return invoke(provider, "getCache", name, false);
        } catch (NoSuchMethodException olderKeycloak) {
            return invoke(provider, "getCache", name);
        }
    }

    /** Sets the offset of Keycloak's own clock, {@code org.keycloak.common.util.Time}, which Infinispan follows. */
    public void setTimeOffset(int seconds) throws Exception {
        requestGate.exclusive(() -> {
            InfinispanClock.prepare(appClassLoader, sessionFactory(), seconds);
            appClassLoader.loadClass("org.keycloak.common.util.Time").getMethod("setOffset", int.class).invoke(null, seconds);
            return null;
        });
    }

    /**
     * Runs a task of Keycloak's timer now and schedules it again. The task takes the gate itself where the timer is gated,
     * so this must not be called while holding the gate.
     */
    public void runScheduledTask(String name) throws Exception {
        Class<?> timerClass = appClassLoader.loadClass("org.keycloak.timer.TimerProvider");
        Class<?> taskClass = appClassLoader.loadClass("org.keycloak.timer.TimerProvider$TimerTaskContext");
        Object session = invoke(sessionFactory(), "create");
        try {
            Object timer = invoke(session, "getProvider", timerClass);
            // Methods are taken from the interfaces: a wrapping timer provider may be an anonymous class.
            Object task = timerClass.getMethod("cancelTask", String.class).invoke(timer, name);
            if (task == null) throw new IllegalArgumentException("No scheduled task named " + name);
            Runnable runnable = (Runnable) taskClass.getMethod("getRunnable").invoke(task);
            long interval = (Long) taskClass.getMethod("getIntervalMillis").invoke(task);
            try {
                runAndWait(runnable);
            } finally {
                timerClass.getMethod("schedule", Runnable.class, long.class, String.class).invoke(timer, runnable, interval, name);
            }
        } finally {
            invoke(session, "close");
        }
    }

    /** On its own thread, as the timer runs it: without the caller's Keycloak session or transaction. */
    private void runAndWait(Runnable runnable) throws InterruptedException {
        Throwable[] failure = new Throwable[1];
        Thread thread = new Thread(runnable, "kctf-scheduled-task");
        thread.setDaemon(true);
        thread.setContextClassLoader(appClassLoader);
        thread.setUncaughtExceptionHandler((ignored, thrown) -> failure[0] = thrown);
        thread.start();
        thread.join(25_000);
        if (thread.isAlive()) throw new IllegalStateException("The task did not finish within 25 seconds");
        if (failure[0] != null) throw new IllegalStateException("The task failed: " + failure[0], failure[0]);
    }

    private static Object invoke(Object target, String name, Object... args) throws Exception {
        Method method = null;
        for (Method candidate : target.getClass().getMethods()) {
            if (!candidate.getName().equals(name) || candidate.getParameterCount() != args.length) continue;
            boolean matches = true;
            for (int i = 0; i < args.length; i++) {
                if (args[i] != null && !wrap(candidate.getParameterTypes()[i]).isAssignableFrom(args[i].getClass())) {
                    matches = false;
                    break;
                }
            }
            if (matches) { method = candidate; break; }
        }
        if (method == null) throw new NoSuchMethodException(target.getClass().getName() + "." + name);
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException failure) {
            Throwable cause = failure.getCause();
            if (cause instanceof Exception exception) throw exception;
            if (cause instanceof Error error) throw error;
            throw new IllegalStateException(cause);
        }
    }

    private static Class<?> wrap(Class<?> type) {
        if (!type.isPrimitive()) return type;
        if (type == boolean.class) return Boolean.class;
        if (type == int.class) return Integer.class;
        if (type == long.class) return Long.class;
        return type;
    }

    @Override public synchronized void close() {
        if (database != null) release();
    }
}
