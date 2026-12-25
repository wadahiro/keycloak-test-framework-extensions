package io.github.wadahiro.keycloak.testframework.time;

import org.junit.jupiter.api.extension.AfterTestExecutionCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * Sets the clock back as soon as a test method returns, so that {@code @AfterEach} methods and the removal of
 * resources run on real time. The Framework removes METHOD resources before it runs any cleanup.
 */
public final class ServerTimeReset implements AfterTestExecutionCallback {
    @Override
    public void afterTestExecution(ExtensionContext context) {
        ServerTimeExtension.ManagedServerTime.SHIFTED.forEach(ServerTimeExtension.ManagedServerTime::runCleanup);
    }
}
