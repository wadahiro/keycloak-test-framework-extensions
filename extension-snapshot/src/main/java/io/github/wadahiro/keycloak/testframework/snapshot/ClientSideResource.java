package io.github.wadahiro.keycloak.testframework.snapshot;

/**
 * Marks an injected resource that holds no Keycloak server state, for example a browser session. {@code @InjectSnapshot}
 * accepts such a resource at any lifecycle, including METHOD, because restoring the server baseline cannot affect it.
 */
public interface ClientSideResource {
}
