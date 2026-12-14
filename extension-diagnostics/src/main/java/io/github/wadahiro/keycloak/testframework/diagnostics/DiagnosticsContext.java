package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.extension.ExtensionContext;
import org.keycloak.testframework.KeycloakIntegrationTestExtension;
import org.keycloak.testframework.injection.InstanceContext;
import org.keycloak.testframework.injection.Registry;

/** What a {@link DiagnosticsSource} may look at. */
public final class DiagnosticsContext {
    private final ExtensionContext extension;
    private final DiagnosticsSettings settings;
    private final Registry registry;

    DiagnosticsContext(ExtensionContext extension, DiagnosticsSettings settings) {
        this.extension = extension;
        this.settings = settings;
        this.registry = registryOf(extension);
    }

    public ExtensionContext extension() { return extension; }
    public DiagnosticsSettings settings() { return settings; }

    /** The live Framework resources of a type (every injected {@code ManagedRealm}, say); empty when none are deployed. */
    public <T> List<T> instances(Class<T> type) {
        List<T> found = new ArrayList<>();
        if (registry == null) return found;
        for (InstanceContext<?, ?> instance : List.copyOf(registry.getDeployedInstances())) {
            Object value = instance.getValue();
            if (type.isInstance(value)) found.add(type.cast(value));
        }
        return found;
    }

    private static Registry registryOf(ExtensionContext context) {
        try {
            // Only a Keycloak integration test has a Registry; asking any other test would create an unused one.
            for (Class<?> type = context.getRequiredTestClass(); type != null; type = type.getEnclosingClass()) {
                if (org.junit.platform.commons.support.AnnotationSupport.isAnnotated(type, org.keycloak.testframework.annotations.KeycloakIntegrationTest.class)) {
                    return KeycloakIntegrationTestExtension.getRegistry(context);
                }
            }
        } catch (RuntimeException | LinkageError unavailable) {
            // fall through: log sources still work without a Registry
        }
        return null;
    }
}
