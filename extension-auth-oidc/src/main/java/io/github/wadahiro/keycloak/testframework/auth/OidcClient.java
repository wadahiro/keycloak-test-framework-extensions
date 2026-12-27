package io.github.wadahiro.keycloak.testframework.auth;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

import org.apache.http.impl.client.CloseableHttpClient;
import org.keycloak.admin.client.resource.ClientResource;
import org.keycloak.testframework.oauth.OAuthClient;
import org.keycloak.testframework.ui.webdriver.ManagedWebDriver;
import org.keycloak.testsuite.util.oauth.AuthorizationEndpointResponse;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;

import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;
import io.github.wadahiro.keycloak.testframework.browser.KeycloakLogin;

/**
 * The Framework's {@link OAuthClient} with an explicit browser. Authorization URLs, token, user-info and
 * other back-channel requests are the Framework's; the login journey runs in the {@link BrowserSession} given to
 * {@link #using}, so it can be Selenium or Playwright.
 *
 * <p>The Framework's own browser methods, such as {@code doLogin}, {@code loginForm().doLogin} and
 * {@code openLogoutForm}, run in the client's default browser (see {@link InjectOidcClient#browser()}), Playwright
 * included; {@code using(session)} does not change where they run. The {@code form_post} response modes need
 * {@code browser = SELENIUM}.</p>
 */
public final class OidcClient extends OAuthClient {
    private final BrowserSession defaultSession;
    /** Where the Framework's browser methods run when that is not its own Selenium driver; otherwise null. */
    private final BrowserSession bridged;

    OidcClient(String baseUrl, CloseableHttpClient httpClient, ManagedWebDriver selenium, BrowserSession defaultSession,
            ClientResource clientResource) {
        super(baseUrl, httpClient, selenium != null ? selenium : driverFor(defaultSession), clientResource);
        this.defaultSession = defaultSession;
        this.bridged = selenium == null ? defaultSession : null;
    }

    /** Starts an authorization-code login in {@code session}. */
    public OidcAuthentication.OidcLoginFlow startLogin(BrowserSession session) {
        return using(session).startLogin();
    }

    /** Starts an authorization-code login in this client's browser (see {@link InjectOidcClient#browser()}). */
    public OidcAuthentication.OidcLoginFlow startLogin() {
        if (defaultSession == null) {
            throw new IllegalStateException(noBrowser());
        }
        return using(defaultSession).startLogin();
    }

    /** Returns the journey helper that drives logins in {@code session}. */
    public OidcAuthentication using(BrowserSession session) {
        return new OidcAuthentication(this, session);
    }

    @Override
    public void fillLoginForm(String username, String password) {
        if (bridged == null) {
            super.fillLoginForm(username, password);
            return;
        }
        if (bridged.currentUrl().startsWith(getRedirectUri())) {
            throw new AssertionError("Keycloak redirected to the client without showing a login form, so the browser "
                    + "is already signed in: use loginForm().doLoginWithCookie(), or end the session first. URL: "
                    + bridged.currentUrl());
        }
        KeycloakLogin.submit(bridged, username, password);
    }

    @Override
    public AuthorizationEndpointResponse parseLoginResponse() {
        if (bridged == null) {
            return super.parseLoginResponse();
        }
        String responseMode = config().getResponseMode();
        if (responseMode != null && responseMode.startsWith("form_post")) {
            throw formPostNeedsSelenium();
        }
        bridged.waitForUrl(OidcClient::isAuthorizationResponse, BrowserSession.DEFAULT_TIMEOUT);
        return new AuthorizationEndpointResponse(this);
    }

    /** The Framework's own condition: the URL carries a code or an error, not merely a text ending in "code=". */
    static boolean isAuthorizationResponse(String url) {
        for (String separator : new String[] { "?", "&", "#" }) {
            if (url.contains(separator + "code=") || url.contains(separator + "error=")) {
                return true;
            }
        }
        return false;
    }

    private static String noBrowser() {
        return "This OIDC client has no browser for the Framework's browser methods (browser = NONE); "
                + "use startLogin(session) or using(session), or inject the client with a browser";
    }

    /**
     * The driver handed to the Framework when there is no Selenium browser. It passes the two operations the
     * Framework's OAuth client needs, opening a URL and reading the current one, to {@code session}; anything else
     * fails.
     */
    private static ManagedWebDriver driverFor(BrowserSession session) {
        InvocationHandler handler = (proxy, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                try {
                    return method.invoke(new Object(), args);
                } catch (InvocationTargetException e) {
                    throw e.getCause();
                }
            }
            if (method.getName().equals("getWindowHandles")) {
                return java.util.Set.of(); // asked once while the Framework validates the driver
            }
            if (session != null && method.getName().equals("getCurrentUrl")) {
                return session.currentUrl();
            }
            if (session != null && method.getName().equals("navigate")) {
                return navigation(session);
            }
            throw unsupported(session);
        };
        WebDriver driver = (WebDriver) Proxy.newProxyInstance(OidcClient.class.getClassLoader(),
                new Class<?>[] { WebDriver.class, JavascriptExecutor.class }, handler);
        return new ManagedWebDriver(driver);
    }

    private static WebDriver.Navigation navigation(BrowserSession session) {
        InvocationHandler handler = (proxy, method, args) -> {
            if (!method.getName().equals("to")) {
                throw unsupported(session);
            }
            String url = String.valueOf(args[0]);
            if (url.contains("response_mode=form_post")) {
                throw formPostNeedsSelenium();
            }
            session.navigate(url);
            return null;
        };
        return (WebDriver.Navigation) Proxy.newProxyInstance(OidcClient.class.getClassLoader(),
                new Class<?>[] { WebDriver.Navigation.class }, handler);
    }

    private static UnsupportedOperationException formPostNeedsSelenium() {
        return new UnsupportedOperationException(
                "The form_post response modes are only read by the Selenium browser; use browser = SELENIUM");
    }

    private static IllegalStateException unsupported(BrowserSession session) {
        return new IllegalStateException(session == null ? noBrowser()
                : "This needs a Selenium browser; inject the client with browser = SELENIUM");
    }
}
