package io.github.wadahiro.keycloak.testframework.snapshot.embedded;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;


/**
 * Captures and restores the H2 database and the Keycloak caches of an application started by the Framework's embedded
 * server. It is the adapters' snapshot control without their request gate and timer gate: HTTP requests and scheduled
 * tasks are not paused, so a snapshot must be taken or restored while the server is idle, which is the case between
 * tests. Everything is reached by reflection through the application's class loader.
 */
final class EmbeddedSnapshotControl implements AutoCloseable {
    private static final String[] CACHES = {"realms", "realmRevisions", "users", "userRevisions", "authorization",
            "authorizationRevisions", "sessions", "clientSessions", "offlineSessions", "offlineClientSessions",
            "loginFailures", "authenticationSessions", "actionTokens", "keys"};

    private final Object application;
    private final ClassLoader appClassLoader;
    private H2DataSnapshot database;
    private Map<String, byte[]> sessionCaches;

    EmbeddedSnapshotControl(Object application, ClassLoader appClassLoader) {
        this.application = Objects.requireNonNull(application);
        this.appClassLoader = Objects.requireNonNull(appClassLoader);
    }

    synchronized void capture() throws Exception {
        captureExclusive();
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

    synchronized void restore() throws Exception {
        restoreExclusive();
    }

    private void restoreExclusive() throws Exception {
        if (database == null) throw new IllegalStateException("No H2 snapshot has been captured");
        database.restore();
        Object sessionFactory = sessionFactory();
        clearCaches(sessionFactory);
        restoreSessionCaches(sessionFactory, sessionCaches);
    }

    synchronized void release() {
        releaseExclusive();
    }

    private void releaseExclusive() {
        if (database == null) throw new IllegalStateException("No H2 snapshot has been captured");
        database.close();
        database = null;
        sessionCaches = null;
    }

    private Object sessionFactory() throws Exception {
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
