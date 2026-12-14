package io.github.wadahiro.keycloak.testframework.playwright;

import java.util.List;

import org.junit.jupiter.api.extension.ExtensionContext;
import org.keycloak.testframework.injection.Dependency;
import org.keycloak.testframework.injection.DependenciesBuilder;
import org.keycloak.testframework.injection.InstanceContext;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.injection.RequestedInstance;
import org.keycloak.testframework.injection.Supplier;
import org.keycloak.testframework.server.KeycloakUrls;

public final class PlaywrightSupplier implements Supplier<ManagedPlaywright, InjectPlaywright> {
    @Override
    public List<Dependency> getDependencies(RequestedInstance<ManagedPlaywright, InjectPlaywright> instance) {
        return DependenciesBuilder.create(PlaywrightRuntime.class, null).add(KeycloakUrls.class).build();
    }

    @Override
    public ManagedPlaywright getValue(InstanceContext<ManagedPlaywright, InjectPlaywright> context) {
        if (context.getLifeCycle() == LifeCycle.GLOBAL) {
            throw new IllegalStateException("@InjectPlaywright does not support LifeCycle.GLOBAL; use METHOD or CLASS. "
                    + "A browser context shared across classes would leak cookies between tests.");
        }
        InjectPlaywright annotation = context.getAnnotation();
        PlaywrightContextConfig config;
        try {
            config = annotation.config().getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Cannot instantiate " + annotation.config().getName()
                    + "; it needs a public no-arg constructor", e);
        }
        ManagedPlaywright session = new ManagedPlaywright(
                context.getDependency(PlaywrightRuntime.class),
                PlaywrightSettings.load(),
                context.getDependency(KeycloakUrls.class).getBase(),
                config,
                () -> context.getRegistry().getCurrentContext());
        session.beginTest();
        return session;
    }

    @Override
    public void onBeforeEach(InstanceContext<ManagedPlaywright, InjectPlaywright> context) {
        if (context.getLifeCycle() == LifeCycle.CLASS) {
            context.getValue().beginTest();
        }
    }

    @Override
    public boolean compatible(InstanceContext<ManagedPlaywright, InjectPlaywright> a,
            RequestedInstance<ManagedPlaywright, InjectPlaywright> b) {
        return a.getAnnotation().config().equals(b.getAnnotation().config());
    }

    @Override
    public void close(InstanceContext<ManagedPlaywright, InjectPlaywright> context) {
        context.getValue().finishTest();
        context.getValue().shutdown();
    }
}
