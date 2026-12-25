package io.github.wadahiro.keycloak.testframework.fixture;

import org.keycloak.Config;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.provider.ProviderFactory;

public abstract class GreetingProviderFactory implements ProviderFactory<GreetingProvider> {
    private String suffix = "";

    @Override
    public GreetingProvider create(KeycloakSession session) {
        String greeting = getId() + suffix;
        return new GreetingProvider() {
            @Override
            public String greet() {
                return greeting;
            }

            @Override
            public void close() {
            }
        };
    }

    @Override
    public void init(Config.Scope config) {
        String configured = config.get("suffix");
        suffix = configured == null ? "" : ":" + configured;
    }

    @Override
    public void postInit(KeycloakSessionFactory factory) {
    }

    @Override
    public void close() {
    }

    /** Keycloak would pick this one if no default provider were configured. */
    public static class Default extends GreetingProviderFactory {
        @Override
        public String getId() {
            return "default";
        }
    }

    public static class Selected extends GreetingProviderFactory {
        @Override
        public String getId() {
            return "selected";
        }
    }
}
