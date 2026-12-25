package io.github.wadahiro.keycloak.testframework.fixture;

import org.keycloak.provider.Provider;

/** Test SPI with several factories of equal order, so that only a configured default can choose between them. */
public interface GreetingProvider extends Provider {
    String greet();
}
