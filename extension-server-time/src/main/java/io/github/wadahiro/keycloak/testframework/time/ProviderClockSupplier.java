package io.github.wadahiro.keycloak.testframework.time;

import java.util.List;

import io.github.wadahiro.keycloak.testframework.clock.ProviderClockScan;

import org.keycloak.testframework.config.Config;
import org.keycloak.testframework.injection.Dependency;
import org.keycloak.testframework.injection.InstanceContext;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.injection.RequestedInstance;
import org.keycloak.testframework.injection.Supplier;
import org.keycloak.testframework.server.KeycloakServer;
import org.keycloak.testframework.server.KeycloakServerConfigBuilder;
import org.keycloak.testframework.server.KeycloakServerConfigInterceptor;

/**
 * Adds the provider clock to the test server, so that providers reading the system clock follow {@link ServerTime}
 * without any change to the tests. It has no dependencies and lives for the whole run, so it does not restart the
 * server. The Quarkus adapter takes the artifact as the switch rather than deploying it as a provider.
 */
final class ProviderClockSupplier implements Supplier<ProviderClockSupplier.ProviderClockMarker, InjectProviderClock>,
        KeycloakServerConfigInterceptor<ProviderClockSupplier.ProviderClockMarker, InjectProviderClock> {
    static final String GROUP_ID = "io.github.wadahiro.keycloak.testframework";
    static final String ARTIFACT_ID = "keycloak-test-framework-provider-clock";
    /** The servers ServerTime supports that apply interceptors; the Undertow adapter turns the clock on by itself. */
    private static final List<String> SERVERS = List.of("embedded", "quarkus-process");

    /** The value type that stands for "the provider clock is configured"; the Framework tells types apart by simple name. */
    static final class ProviderClockMarker { }

    @Override public String getAlias() { return "provider-clock"; }
    @Override public LifeCycle getDefaultLifecycle() { return LifeCycle.GLOBAL; }
    @Override public ProviderClockMarker getValue(InstanceContext<ProviderClockMarker, InjectProviderClock> context) { return new ProviderClockMarker(); }

    @Override public boolean compatible(InstanceContext<ProviderClockMarker, InjectProviderClock> a, RequestedInstance<ProviderClockMarker, InjectProviderClock> b) {
        return true;
    }

    @Override public List<Dependency> getDependencies(RequestedInstance<ProviderClockMarker, InjectProviderClock> instance) {
        return List.of();
    }

    @Override
    public KeycloakServerConfigBuilder intercept(KeycloakServerConfigBuilder config, InstanceContext<ProviderClockMarker, InjectProviderClock> context) {
        if (!ProviderClockScan.enabled() || !SERVERS.contains(Config.getSelectedSupplier(KeycloakServer.class))) return config;
        return config.dependency(GROUP_ID, ARTIFACT_ID);
    }
}
