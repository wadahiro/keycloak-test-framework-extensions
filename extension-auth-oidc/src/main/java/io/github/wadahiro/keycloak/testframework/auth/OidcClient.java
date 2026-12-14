package io.github.wadahiro.keycloak.testframework.auth;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

import org.apache.http.impl.client.CloseableHttpClient;
import org.keycloak.admin.client.resource.ClientResource;
import org.keycloak.testframework.oauth.OAuthClient;
import org.keycloak.testframework.ui.webdriver.ManagedWebDriver;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebDriver;

import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;
import io.github.wadahiro.keycloak.testframework.browser.SeleniumBrowserSession;

/**
 * The Framework's {@link OAuthClient} with an explicit browser. Authorization URLs, token, user-info and
 * other back-channel requests are the Framework's; the login journey runs in the {@link BrowserSession} given to
 * {@link #using}, so it can be Selenium or Playwright.
 */
public final class OidcClient extends OAuthClient {
    private final BrowserSession defaultSession;

    OidcClient(String baseUrl, CloseableHttpClient httpClient, ManagedWebDriver selenium, BrowserSession defaultSession,
            ClientResource clientResource) {
        super(baseUrl, httpClient, selenium != null ? selenium : withoutBrowser(), clientResource);
        this.defaultSession = defaultSession;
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

    private static String noBrowser() {
        return "This OIDC client has no Selenium browser; use browser = SELENIUM for the Framework's browser methods, "
                + "or drive the login with using(session)";
    }

    /** A driver that fails with {@link #noBrowser()} when a Framework browser method is used by mistake. */
    private static ManagedWebDriver withoutBrowser() {
        InvocationHandler fail = (proxy, method, args) -> {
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
            throw new IllegalStateException(noBrowser());
        };
        WebDriver driver = (WebDriver) Proxy.newProxyInstance(OidcClient.class.getClassLoader(),
                new Class<?>[] { WebDriver.class, JavascriptExecutor.class }, fail);
        return new ManagedWebDriver(driver);
    }
}
