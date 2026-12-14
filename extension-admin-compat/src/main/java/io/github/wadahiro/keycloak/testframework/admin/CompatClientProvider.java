package io.github.wadahiro.keycloak.testframework.admin;

import javax.net.ssl.SSLContext;

import org.keycloak.admin.client.spi.ResteasyClientProvider;

import jakarta.ws.rs.client.Client;
import jakarta.ws.rs.client.WebTarget;

/** Whatever HTTP client provider the admin client resolved, with {@link CompatRequestFilter} added to its clients. */
final class CompatClientProvider implements ResteasyClientProvider {
    private final ResteasyClientProvider delegate;

    CompatClientProvider(ResteasyClientProvider delegate) {
        this.delegate = delegate;
    }

    @Override
    public Client newRestEasyClient(Object customJacksonProvider, SSLContext sslContext, boolean disableTrustManager) {
        Client client = delegate.newRestEasyClient(customJacksonProvider, sslContext, disableTrustManager);
        client.register(new CompatRequestFilter());
        client.register(new CompatResponseHint());
        return client;
    }

    @Override
    public <R> R targetProxy(WebTarget target, Class<R> targetClass) {
        return delegate.targetProxy(target, targetClass);
    }
}
