package consumer.example;

import org.keycloak.testframework.server.KeycloakServerConfig;
import org.keycloak.testframework.server.KeycloakServerConfigBuilder;

public class ConsumerServerConfig implements KeycloakServerConfig {
    @Override public KeycloakServerConfigBuilder configure(KeycloakServerConfigBuilder builder) {
        return builder.dependencyCurrentProject();
    }
}
