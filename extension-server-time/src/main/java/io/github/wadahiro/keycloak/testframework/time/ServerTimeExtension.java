package io.github.wadahiro.keycloak.testframework.time;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.keycloak.common.util.Time;

import org.keycloak.testframework.TestFrameworkExtension;
import org.keycloak.testframework.injection.DependenciesBuilder;
import org.keycloak.testframework.injection.Dependency;
import org.keycloak.testframework.injection.InstanceContext;
import org.keycloak.testframework.injection.ManagedTestResource;
import org.keycloak.testframework.injection.RequestedInstance;
import org.keycloak.testframework.injection.Supplier;
import org.keycloak.testframework.injection.SupplierOrder;
import org.keycloak.testframework.server.KeycloakServer;

public final class ServerTimeExtension implements TestFrameworkExtension {
    @Override public List<Class<?>> alwaysEnabledValueTypes() {
        return List.of(ServerTime.class, ProviderClockSupplier.ProviderClockMarker.class);
    }

    @Override public List<Supplier<?, ?>> suppliers() {
        return List.of(new ServerTimeSupplier(), new ProviderClockSupplier());
    }

    static final class ServerTimeSupplier implements Supplier<ServerTime, InjectServerTime> {
        /** Deployed before realms, so the clock is reset before their admin calls clean them up. */
        @Override public int order() { return (SupplierOrder.KEYCLOAK_SERVER + SupplierOrder.BEFORE_REALM) / 2; }

        @Override
        public List<Dependency> getDependencies(RequestedInstance<ServerTime, InjectServerTime> context) {
            return DependenciesBuilder.create(KeycloakServer.class).build();
        }

        @Override
        public ServerTime getValue(InstanceContext<ServerTime, InjectServerTime> context) {
            return forServer(context.getDependency(KeycloakServer.class));
        }

        static ManagedServerTime forServer(KeycloakServer server) {
            if (server instanceof ServerTimeBackend backend) return new ManagedServerTime(backend);
            if (server instanceof org.keycloak.testframework.server.EmbeddedKeycloakServer) {
                return new ManagedServerTime(new EmbeddedServerTime(server));
            }
            // Every test requests this value, used or not, so an unsupported server only fails when it is used.
            return new ManagedServerTime(new UnsupportedServerTime());
        }

        @Override
        public boolean compatible(InstanceContext<ServerTime, InjectServerTime> a, RequestedInstance<ServerTime, InjectServerTime> b) {
            return true;
        }

        @Override
        public void close(InstanceContext<ServerTime, InjectServerTime> context) {
            ((ManagedServerTime) context.getValue()).runCleanup();
        }
    }

    private static final class UnsupportedServerTime implements ServerTimeBackend {
        private static IllegalStateException unsupported() {
            return new IllegalStateException("ServerTime needs kc.test.server=embedded, or a runtime adapter"
                    + " (keycloak-test-framework-quarkus for Keycloak 19-26, keycloak-test-framework-undertow for 15)");
        }

        @Override public void setTimeOffset(int seconds) { throw unsupported(); }
        @Override public void runScheduledTask(String name) { throw unsupported(); }
        @Override public boolean isRunning() { return false; }
    }

    /** Resets the offset after each test method, so it cannot leak into the next test on the shared server. */
    static final class ManagedServerTime extends ManagedTestResource implements ServerTime {
        /** Servers that are ahead or behind, for {@link ServerTimeReset}. */
        static final Set<ManagedServerTime> SHIFTED = ConcurrentHashMap.newKeySet();

        private final ServerTimeBackend backend;
        private int offset;

        ManagedServerTime(ServerTimeBackend backend) { this.backend = backend; }

        @Override public synchronized void set(Duration value) {
            int seconds = Math.toIntExact(value.toSeconds());
            backend.setTimeOffset(seconds);
            // The admin client decides with the test JVM's clock when to renew its token, so that moves too.
            Time.setOffset(seconds);
            offset = seconds;
            if (seconds == 0) SHIFTED.remove(this);
            else SHIFTED.add(this);
        }

        @Override public synchronized Duration get() { return Duration.ofSeconds(offset); }

        @Override public void runScheduledTask(String name) { backend.runScheduledTask(name); }

        @Override public synchronized void runCleanup() {
            try {
                if (offset != 0 && backend.isRunning()) reset();
            } finally {
                // Also when the server could not be reset: the test JVM's clock must not reach the next class.
                if (offset != 0) {
                    Time.setOffset(0);
                    offset = 0;
                }
                SHIFTED.remove(this);
            }
        }
    }
}
