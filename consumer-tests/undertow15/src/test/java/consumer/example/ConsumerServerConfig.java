package consumer.example;

import org.keycloak.testframework.server.KeycloakServerConfig;
import org.keycloak.testframework.server.KeycloakServerConfigBuilder;
import io.github.wadahiro.keycloak.testframework.providers.ProviderFiles;

public class ConsumerServerConfig implements KeycloakServerConfig {
    @Override public KeycloakServerConfigBuilder configure(KeycloakServerConfigBuilder builder) {
        return ProviderFiles.add(builder, System.getProperty("consumer.provider.classes"));
    }
}
