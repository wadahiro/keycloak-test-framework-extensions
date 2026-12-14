package io.github.wadahiro.keycloak.testframework.playwright;

import java.util.List;

import org.keycloak.testframework.TestFrameworkExtension;
import org.keycloak.testframework.injection.Supplier;

public final class PlaywrightTestFrameworkExtension implements TestFrameworkExtension {
    @Override
    public List<Supplier<?, ?>> suppliers() {
        return List.of(new PlaywrightRuntimeSupplier(), new PlaywrightSupplier());
    }
}
