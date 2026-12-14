package io.github.wadahiro.keycloak.testframework.playwright;

import org.keycloak.testframework.injection.InstanceContext;
import org.keycloak.testframework.injection.RequestedInstance;
import org.keycloak.testframework.injection.Supplier;

/** Starts the Playwright driver and browser once per test run. Has no server dependency. */
public final class PlaywrightRuntimeSupplier implements Supplier<PlaywrightRuntime, InjectPlaywrightRuntime> {
    @Override
    public PlaywrightRuntime getValue(InstanceContext<PlaywrightRuntime, InjectPlaywrightRuntime> context) {
        return new PlaywrightRuntime(PlaywrightSettings.load());
    }

    @Override
    public boolean compatible(InstanceContext<PlaywrightRuntime, InjectPlaywrightRuntime> a,
            RequestedInstance<PlaywrightRuntime, InjectPlaywrightRuntime> b) {
        return true;
    }

    @Override
    public void close(InstanceContext<PlaywrightRuntime, InjectPlaywrightRuntime> context) {
        context.getValue().close();
    }
}
