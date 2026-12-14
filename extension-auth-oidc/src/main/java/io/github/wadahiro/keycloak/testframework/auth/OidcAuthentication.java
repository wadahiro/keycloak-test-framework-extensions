package io.github.wadahiro.keycloak.testframework.auth;

import org.keycloak.testframework.oauth.OAuthClient;
import org.keycloak.testframework.ui.webdriver.ManagedWebDriver;

import io.github.wadahiro.keycloak.testframework.browser.AuthorizationResponse;
import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;
import io.github.wadahiro.keycloak.testframework.browser.SeleniumBrowserSession;

/**
 * Browser-flow adapter for the Framework's OIDC client.
 *
 * <p>Keep using {@code @InjectOAuthClient} to configure the application client. This adapter
 * gives OIDC the same browser entry point as the SAML helper without replacing the Framework's
 * protocol-specific token APIs. The browser is a {@link BrowserSession}, so the journey runs on
 * Selenium or Playwright alike; only the authorization URL and token requests use the Framework client.</p>
 */
public final class OidcAuthentication {
    private final OAuthClient client;
    private final BrowserSession browser;

    public OidcAuthentication(OAuthClient client, BrowserSession browser) {
        this.client = client;
        this.browser = browser;
    }

    /** Convenience for the Framework's Selenium driver. */
    public OidcAuthentication(OAuthClient client, ManagedWebDriver browser) {
        this(client, SeleniumBrowserSession.of(browser));
    }

    /** Starts an authorization-code login journey in the supplied browser session. */
    public OidcLoginFlow startLogin() {
        browser.navigate(client.loginForm().build());
        return new OidcLoginFlow();
    }

    public final class OidcLoginFlow implements InteractiveAuthenticationFlow {
        private OidcLoginFlow() {
        }

        @Override
        public BrowserSession browser() {
            return browser;
        }

        /**
         * Waits for the browser callback and returns the authorization response. When the browser does not reach the
         * client's redirect URI in time, {@code redirected()} is false and the other fields are null.
         */
        public OidcAuthorizationResult awaitAuthorizationResponse() {
            try {
                AuthorizationResponse response = AuthorizationResponse.await(browser, client.getRedirectUri());
                return new OidcAuthorizationResult(true, response.code(), response.state(), response.error(), response.errorDescription());
            } catch (AssertionError notRedirected) {
                return new OidcAuthorizationResult(false, null, null, null, null);
            }
        }
    }
}
