package io.github.wadahiro.keycloak.testframework.admin;

import java.util.List;

import org.keycloak.admin.client.Keycloak;
import org.keycloak.testframework.TestFrameworkExtension;
import org.keycloak.testframework.injection.Supplier;

/**
 * Wraps the admin client's HTTP client provider in {@link CompatClientProvider} when the Framework loads its
 * extensions, before any admin client is created. It adds no supplier. The wrapped provider is whatever the admin
 * client had resolved (its default, or one a project registered as a {@code ServiceLoader} service), so a project's
 * own provider keeps working. A provider that is set or a client that is built with its own HTTP client after this
 * point is not wrapped.
 */
public final class AdminClientCompatExtension implements TestFrameworkExtension {
    static {
        var resolved = Keycloak.getClientProvider();
        if (!(resolved instanceof CompatClientProvider)) Keycloak.setClientProvider(new CompatClientProvider(resolved));
    }

    @Override
    public List<Supplier<?, ?>> suppliers() {
        return List.of();
    }
}
