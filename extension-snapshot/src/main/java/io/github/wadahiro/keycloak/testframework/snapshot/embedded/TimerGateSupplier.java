package io.github.wadahiro.keycloak.testframework.snapshot.embedded;

import java.util.List;

import org.keycloak.testframework.config.Config;
import org.keycloak.testframework.injection.InstanceContext;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.injection.RequestedInstance;
import org.keycloak.testframework.injection.Supplier;
import org.keycloak.testframework.server.KeycloakServer;
import org.keycloak.testframework.server.KeycloakServerConfigBuilder;
import org.keycloak.testframework.server.KeycloakServerConfigInterceptor;

/**
 * Starts the Framework's embedded server with the gated timer provider, so Keycloak's scheduled tasks run inside the
 * snapshot gate from the moment they are registered. It has no dependencies and lives for the whole run, so it does
 * not restart the server. It changes nothing for other servers.
 */
final class TimerGateSupplier implements Supplier<TimerGateSupplier.Marker, InjectTimerGate>,
        KeycloakServerConfigInterceptor<TimerGateSupplier.Marker, InjectTimerGate> {
    static final String GROUP_ID = "io.github.wadahiro.keycloak.testframework";
    static final String ARTIFACT_ID = "keycloak-test-framework-snapshot-timer";
    /** The id of {@code GatedTimerFactory}. */
    static final String PROVIDER_ID = "snapshot-barrier";

    /** The value type that stands for "the gated timer is configured". */
    static final class Marker { }

    @Override public String getAlias() { return "snapshot-timer"; }
    @Override public int order() { return 1900; }
    @Override public LifeCycle getDefaultLifecycle() { return LifeCycle.GLOBAL; }
    @Override public Marker getValue(InstanceContext<Marker, InjectTimerGate> context) { return new Marker(); }

    @Override public boolean compatible(InstanceContext<Marker, InjectTimerGate> a, RequestedInstance<Marker, InjectTimerGate> b) {
        return true;
    }

    @Override public List<org.keycloak.testframework.injection.Dependency> getDependencies(RequestedInstance<Marker, InjectTimerGate> instance) {
        return List.of();
    }

    @Override
    public KeycloakServerConfigBuilder intercept(KeycloakServerConfigBuilder config, InstanceContext<Marker, InjectTimerGate> context) {
        if (!"embedded".equals(Config.getSelectedSupplier(KeycloakServer.class))) return config;
        return config.dependency(GROUP_ID, ARTIFACT_ID).option("spi-timer--provider", PROVIDER_ID);
    }
}
