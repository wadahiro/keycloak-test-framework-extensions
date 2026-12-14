package io.github.wadahiro.keycloak.testframework.snapshot.embedded;

import java.util.List;

import io.github.wadahiro.keycloak.testframework.snapshot.DisabledSnapshot;
import io.github.wadahiro.keycloak.testframework.snapshot.InjectSnapshot;
import io.github.wadahiro.keycloak.testframework.snapshot.Snapshot;
import io.github.wadahiro.keycloak.testframework.snapshot.SnapshotActivation;
import io.github.wadahiro.keycloak.testframework.snapshot.SnapshotParticipant;
import org.keycloak.testframework.TestFrameworkExtension;
import org.keycloak.testframework.injection.InstanceContext;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.injection.RequestedInstance;
import org.keycloak.testframework.injection.Supplier;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.server.KeycloakServer;

/** Snapshot reset on the Framework's own embedded server, with no runtime adapter. */
public final class EmbeddedSnapshotExtension implements TestFrameworkExtension {
    static {
        // The HTTP gate adds a route to Quarkus' Vert.x router, which the embedded Keycloak drops as an unused bean
        // unless it is marked unremovable. Quarkus reads this before the server starts, and the Framework loads its
        // extensions before it starts one.
        String key = "quarkus.arc.unremovable-types", router = "io.vertx.ext.web.Router";
        String current = System.getProperty(key);
        if (current == null || current.isBlank()) System.setProperty(key, router);
        else if (!java.util.Arrays.asList(current.split(",")).contains(router)) System.setProperty(key, current + "," + router);
    }

    @Override public List<Class<?>> alwaysEnabledValueTypes() { return List.of(Snapshot.class, TimerGateSupplier.Marker.class); }
    @Override public List<Supplier<?, ?>> suppliers() { return List.of(new EmbeddedSnapshotSupplier(), new TimerGateSupplier()); }

    static final class EmbeddedSnapshotSupplier implements Supplier<Snapshot, InjectSnapshot> {
        @Override public int order() { return 2000; }
        @Override public String getAlias() { return "embedded-snapshot"; }

        @Override
        public List<org.keycloak.testframework.injection.Dependency> getDependencies(
                org.keycloak.testframework.injection.RequestedInstance<Snapshot, InjectSnapshot> context) {
            return org.keycloak.testframework.injection.DependenciesBuilder.create(KeycloakServer.class).build();
        }

        @Override
        public Snapshot getValue(InstanceContext<Snapshot, InjectSnapshot> context) {
            rejectParallel(context);
            if (!SnapshotActivation.isEnabled(context.getRegistry().getCurrentContext().getRequiredTestClass())) {
                return new DisabledSnapshot();
            }
            KeycloakServer server = context.getDependency(KeycloakServer.class);
            if (!(server instanceof org.keycloak.testframework.server.EmbeddedKeycloakServer)) {
                throw new IllegalArgumentException("@InjectSnapshot on this server needs kc.test.server=embedded, or a runtime adapter"
                        + " (keycloak-test-framework-quarkus for Keycloak 19-26, keycloak-test-framework-undertow for 15)");
            }
            return new EmbeddedSnapshot(server);
        }

        @Override public boolean compatible(InstanceContext<Snapshot, InjectSnapshot> a,
                RequestedInstance<Snapshot, InjectSnapshot> b) { return true; }

        @Override
        public void onBeforeEach(InstanceContext<Snapshot, InjectSnapshot> context) {
            if (context.getValue() instanceof DisabledSnapshot) {
                return;
            }
            for (InstanceContext<?, ?> resource : context.getRegistry().getDeployedInstances()) {
                if (resource.getValue() instanceof io.github.wadahiro.keycloak.testframework.snapshot.ClientSideResource) {
                    continue; // holds no server state, so a restore cannot affect it at any lifecycle
                }
                if (resource.getLifeCycle() == LifeCycle.METHOD) {
                    throw new IllegalArgumentException("@InjectSnapshot requires CLASS resources; METHOD resource: "
                            + resource.getRequestedValueType().getSimpleName());
                }
                if (resource.getLifeCycle() == LifeCycle.GLOBAL
                        && (resource.getRequestedValueType() == ManagedRealm.class
                                || resource.getValue() instanceof SnapshotParticipant)) {
                    throw new IllegalArgumentException("@InjectSnapshot cannot be combined with GLOBAL stateful resource: "
                            + resource.getRequestedValueType().getSimpleName()
                            + ". Use CLASS lifecycle so each test class has an isolated baseline.");
                }
                if (resource.getValue() instanceof SnapshotParticipant participant) {
                    ((EmbeddedSnapshot) context.getValue()).addParticipant(participant);
                }
                if (resource != context) resource.registerDependent(context);
            }
        }

        @Override public void close(InstanceContext<Snapshot, InjectSnapshot> context) {
            if (context.getValue() instanceof EmbeddedSnapshot snapshot) snapshot.close();
        }
    }


    private static void rejectParallel(InstanceContext<?, ?> context) {
        if (context.getRegistry().getCurrentContext().getConfigurationParameter("junit.jupiter.execution.parallel.enabled")
                .map(Boolean::parseBoolean).orElse(false)) {
            throw new IllegalArgumentException("Snapshot reset does not support JUnit parallel execution");
        }
    }
}
