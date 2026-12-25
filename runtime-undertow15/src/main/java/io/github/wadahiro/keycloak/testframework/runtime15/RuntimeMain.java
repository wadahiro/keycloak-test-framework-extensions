package io.github.wadahiro.keycloak.testframework.runtime15;

import io.github.wadahiro.keycloak.testframework.infinispan.InfinispanClock;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.*;
import java.util.Base64;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.keycloak.connections.infinispan.InfinispanConnectionProvider;
import org.keycloak.connections.jpa.JpaConnectionProvider;
import org.keycloak.models.*;
import org.keycloak.timer.TimerProvider;

/** Private parent-process protocol; no reset endpoint is exposed over HTTP. */
public final class RuntimeMain {
    private static final String PREFIX = "KCTF_CONTROL ";
    private static final AtomicBoolean stopped = new AtomicBoolean();
    private static EmbeddedRuntime runtime;
    private static H2DatabaseSnapshot snapshot;
    private static Connection db;
    private static SessionCacheSnapshot sessions;
    private static String lease;

    public static void main(String[] args) throws Exception {
        if (Runtime.version().feature() != 11) throw new IllegalArgumentException("Keycloak 15 runtime requires Java 11");
        var logConfig = RuntimeMain.class.getResource("/log4j.properties");
        if (logConfig != null) org.apache.log4j.PropertyConfigurator.configure(logConfig);
        String jdbc = "jdbc:h2:mem:kctf_" + UUID.randomUUID() + ";DB_CLOSE_DELAY=0;LOCK_TIMEOUT=5000";
        System.setProperty("kctf.jdbc", jdbc);
        runtime = new EmbeddedRuntime();
        Runtime.getRuntime().addShutdownHook(new Thread(RuntimeMain::stop, "keycloak-runtime-stop"));
        try {
            String url = runtime.start(Path.of(args[0]).toString());
            db = DriverManager.getConnection(jdbc, "sa", "");
            System.out.println(PREFIX + "READY " + url);
            try (BufferedReader input = new BufferedReader(new InputStreamReader(System.in, java.nio.charset.StandardCharsets.UTF_8))) {
                for (String line; (line = input.readLine()) != null;) {
                    if (line.equals("STOP")) break;
                    String[] fields = line.split(" ", -1);
                    if (fields.length == 3 && (fields[0].equals("TIME_OFFSET") || fields[0].equals("RUN_TASK"))) {
                        timeCommand(fields[0], fields[1], fields[2]);
                        continue;
                    }
                    String id = fields.length == 2 ? fields[1] : "invalid";
                    try {
                        long started = System.nanoTime();
                        if (fields.length != 2) throw new IllegalArgumentException("Invalid control request");
                        UUID.fromString(id);
                        RequestGate.exclusive(() -> { command(fields[0], id); return null; });
                        System.out.println(PREFIX + "OK " + fields[0] + " " + id + " " + (System.nanoTime() - started) / 1e6);
                    } catch (Throwable failure) {
                        RequestGate.poisoned = true;
                        failure.printStackTrace(System.err);
                        System.out.println(PREFIX + "ERROR " + fields[0] + " " + id);
                        System.out.flush();
                        break;
                    }
                    System.out.flush();
                }
            }
        } finally { stop(); }
    }

    /**
     * Not run under the gate as a whole, because a scheduled task takes it itself; changing the offset takes it on its
     * own. A failure fails the test but keeps the server.
     */
    private static void timeCommand(String op, String id, String argument) {
        try {
            if (op.equals("TIME_OFFSET")) setTimeOffset(Integer.parseInt(argument));
            else runScheduledTask(new String(Base64.getDecoder().decode(argument), StandardCharsets.UTF_8));
            System.out.println(PREFIX + "OK " + op + " " + id);
        } catch (Throwable failure) {
            failure.printStackTrace(System.err);
            System.out.println(PREFIX + "FAILED " + op + " " + id + " "
                    + Base64.getEncoder().encodeToString(String.valueOf(failure.getMessage()).getBytes(StandardCharsets.UTF_8)));
        }
        System.out.flush();
    }

    private static void setTimeOffset(int seconds) throws Exception {
        RequestGate.exclusive(() -> {
            InfinispanClock.prepare(RuntimeMain.class.getClassLoader(), runtime.sessionFactory(), seconds);
            org.keycloak.common.util.Time.setOffset(seconds);
            return null;
        });
    }

    private static void runScheduledTask(String name) throws InterruptedException {
        KeycloakSession session = ((KeycloakSessionFactory) runtime.sessionFactory()).create();
        try {
            TimerProvider timer = session.getProvider(TimerProvider.class);
            TimerProvider.TimerTaskContext task = timer.cancelTask(name);
            if (task == null) throw new IllegalArgumentException("No scheduled task named " + name);
            try {
                Throwable[] failure = new Throwable[1];
                Thread thread = new Thread(task.getRunnable(), "kctf-scheduled-task");
                thread.setDaemon(true);
                thread.setUncaughtExceptionHandler((ignored, thrown) -> failure[0] = thrown);
                thread.start();
                thread.join(25_000);
                if (thread.isAlive()) throw new IllegalStateException("The task did not finish within 25 seconds");
                if (failure[0] != null) throw new IllegalStateException("The task failed: " + failure[0], failure[0]);
            } finally {
                timer.schedule(task.getRunnable(), task.getIntervalMillis(), name);
            }
        } finally {
            session.close();
        }
    }

    private static void command(String op, String id) throws Exception {
        if (op.equals("CAPTURE")) {
            if (snapshot != null) throw new IllegalStateException("Only one snapshot owner is allowed");
            snapshot = new H2DatabaseSnapshot(db);
            sessions = new SessionCacheSnapshot((KeycloakSessionFactory) runtime.sessionFactory());
            lease = id;
        } else {
            if (snapshot == null || !id.equals(lease)) throw new IllegalStateException("Snapshot lease does not match");
            if (op.equals("RESTORE")) { snapshot.restore(); clearCaches(); sessions.restore((KeycloakSessionFactory) runtime.sessionFactory()); }
            else if (op.equals("RELEASE")) { snapshot.close(); snapshot = null; sessions = null; lease = null; }
            else throw new IllegalArgumentException("Unknown control command " + op);
        }
    }

    private static void clearCaches() {
        KeycloakSessionFactory factory = (KeycloakSessionFactory) runtime.sessionFactory();
        KeycloakSession session = factory.create();
        KeycloakTransaction tx = session.getTransactionManager();
        try {
            tx.begin();
            session.getProvider(JpaConnectionProvider.class).getEntityManager().getEntityManagerFactory().getCache().evictAll();
            InfinispanConnectionProvider caches = session.getProvider(InfinispanConnectionProvider.class);
            for (String name : new String[]{"realms", "realmRevisions", "users", "userRevisions", "authorization",
                    "authorizationRevisions", "sessions", "clientSessions", "offlineSessions", "offlineClientSessions",
                    "loginFailures", "authenticationSessions", "actionTokens", "keys"}) caches.getCache(name).clear();
            tx.commit();
        } catch (RuntimeException | Error failure) {
            if (tx.isActive()) tx.rollback();
            throw failure;
        } finally { session.close(); }
    }

    private static void stop() {
        if (!stopped.compareAndSet(false, true)) return;
        try {
            if (snapshot != null) snapshot.close();
            if (db != null) db.close();
        } catch (Exception failure) { failure.printStackTrace(System.err); }
        finally {
            try { if (runtime != null) runtime.stop(); }
            catch (Exception failure) { failure.printStackTrace(System.err); }
        }
    }
}
