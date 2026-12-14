package io.github.wadahiro.keycloak.testframework.auth;

import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;
import io.github.wadahiro.keycloak.testframework.browser.KeycloakLogin;

/**
 * A browser-driven Keycloak authentication journey.
 *
 * <p>The journey deliberately does not prescribe screens or protocol. Tests can drive login,
 * registration, password reset, required actions, custom authenticators, themes, and broker
 * redirects through the same browser session, then use the protocol-specific client
 * to inspect the result. The session is engine-neutral; call {@code unwrap(...)} for the
 * engine's own API (for example {@code ManagedWebDriver} or Playwright's {@code Page}).</p>
 */
public interface InteractiveAuthenticationFlow {

    /** Returns the browser session currently positioned in this authentication journey. */
    BrowserSession browser();

    /** Fills and submits Keycloak's own login form in {@link #browser()}. */
    default void login(String username, String password) {
        KeycloakLogin.submit(browser(), username, password);
    }
}
