package io.github.wadahiro.keycloak.testframework.embedded;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.realm.UserBuilder;

import io.github.wadahiro.keycloak.testframework.browser.AuthorizationResponse;
import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.KeycloakPages;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.PlaywrightBrowserSession;

/** Playwright session against the Framework's server: login through the browser, and isolation between tests. */
@KeycloakIntegrationTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
public class PlaywrightLoginIT {
    @InjectRealm(config = PwRealm.class)
    ManagedRealm realm;

    @InjectOidcClient
    OidcClient app;

    @InjectPlaywright
    ManagedPlaywright pw;

    @Test
    @Order(1)
    void loginThroughTheAuthorizationEndpoint() {
        var page = pw.page();
        page.navigate(app.loginForm().build());
        page.locator("#username").waitFor();
        KeycloakPages.login(page, "alice", "secret");
        AuthorizationResponse response = AuthorizationResponse.await(PlaywrightBrowserSession.of(page), app.getRedirectUri());
        assertTrue(response.isSuccess(), "authorization error: " + response.error());
        assertNotNull(app.doAccessTokenRequest(response.code()).getAccessToken());
        assertFalse(pw.context().cookies().isEmpty());
    }

    @Test
    @Order(5)
    void theClientLogsInWithThePlaywrightSessionByDefault() {
        var flow = app.startLogin();
        flow.login("alice", "secret");
        var result = flow.awaitAuthorizationResponse();
        assertTrue(result.redirected(), "authorization error: " + result.error());
        assertNotNull(app.doAccessTokenRequest(result.code()).getAccessToken());
        assertFalse(pw.context().cookies().isEmpty(), "the login did not run in the injected Playwright session");
    }

    @Test
    @Order(2)
    void nextTestStartsWithoutTheEarlierSession() {
        assertTrue(pw.context().cookies().isEmpty(), "cookies leaked from the previous test");
        var page = pw.page();
        page.navigate(app.loginForm().build());
        page.locator("#username").waitFor();
        assertEquals(1, page.locator("#username").count());
    }

    @Test
    @Order(3)
    void twoUsersInOneTest() {
        var other = pw.newContext().newPage();
        other.navigate(app.loginForm().build());
        other.locator("#username").waitFor();
        KeycloakPages.login(other, "alice", "secret");
        assertTrue(AuthorizationResponse.await(PlaywrightBrowserSession.of(other), app.getRedirectUri()).isSuccess());
        var first = pw.page();
        first.navigate(app.loginForm().build());
        first.locator("#username").waitFor();
    }

    @Test
    @Order(4)
    void aThemeThatKeepsOnlyTheFieldNamesNeedsNoSetup() {
        var page = pw.page();
        // The stock page without the ids, as a custom theme that names its elements differently would serve it.
        page.route("**/protocol/openid-connect/auth**", route -> {
            var response = route.fetch();
            String html = response.text().replaceAll("\\sid=\"(username|password|kc-login)\"", "");
            route.fulfill(new com.microsoft.playwright.Route.FulfillOptions().setResponse(response).setBody(html));
        });
        page.navigate(app.loginForm().build());
        assertEquals(0, page.locator("#username, #password, #kc-login").count(), "the ids were not removed");
        KeycloakPages.login(page, "alice", "secret");
        assertTrue(AuthorizationResponse.await(PlaywrightBrowserSession.of(page), app.getRedirectUri()).isSuccess());
    }

    public static class PwRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.users(UserBuilder.create("alice").password("secret").email("alice@example.org").name("Alice", "Test"));
        }
    }

    @Test
    void frameworkBrowserMethodsFailClearlyWithoutSelenium() {
        IllegalStateException e = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, app::openLoginForm);
        assertTrue(e.getMessage().contains("using(session)"), e.getMessage());
    }
}