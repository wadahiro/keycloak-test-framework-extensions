package io.github.wadahiro.keycloak.testframework.undertow;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.oauth.OAuthClient;
import org.keycloak.testframework.oauth.annotations.InjectOAuthClient;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.realm.UserBuilder;
import org.keycloak.testframework.ui.annotations.InjectPage;
import org.keycloak.testframework.ui.annotations.InjectWebDriver;
import org.keycloak.testframework.ui.page.LoginPage;
import org.keycloak.testframework.ui.page.LoginPasswordResetPage;
import org.keycloak.testframework.ui.page.LoginPasswordUpdatePage;
import org.keycloak.testframework.ui.webdriver.ManagedWebDriver;

import io.github.wadahiro.keycloak.testframework.mail.InjectMailInbox;
import io.github.wadahiro.keycloak.testframework.mail.Mail;
import io.github.wadahiro.keycloak.testframework.mail.MailInbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Password-reset flow driven through the in-memory SMTP server. */
@KeycloakIntegrationTest
public class MailPasswordResetIT {
    @InjectRealm(config = ResetRealm.class)
    ManagedRealm realm;

    @InjectMailInbox
    MailInbox mail;

    @InjectOAuthClient
    OAuthClient app;

    @InjectPage
    LoginPage loginPage;

    @InjectPage
    LoginPasswordResetPage resetPage;

    @InjectPage
    LoginPasswordUpdatePage updatePage;

    @InjectWebDriver(lifecycle = LifeCycle.CLASS)
    ManagedWebDriver browser;

    @Test
    void resetPasswordLinkArrivesByMailAndWorks() {
        app.openLoginForm();
        BrowserPageAssertions.waitForLoginForm(browser);
        loginPage.resetPassword();
        resetPage.changePassword("alice");

        Mail reset = mail.awaitMail();
        assertEquals(java.util.List.of("alice@example.test"), reset.to());
        browser.driver().navigate().to(reset.link("action-token"));

        updatePage.changePassword("new-password", "new-password");

        // Keycloak signs the user in after the update and redirects back to the client.
        var authorization = app.parseLoginResponse();
        assertTrue(authorization.isRedirected(), "Reset flow did not return to the OIDC client");
        assertTrue(app.doAccessTokenRequest(authorization.getCode()).isSuccess());
        assertTrue(app.passwordGrantRequest("alice", "new-password").send().isSuccess());
    }

    static class ResetRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.resetPasswordAllowed(true).users(UserBuilder.create("alice")
                    .name("Alice", "Example").email("alice@example.test").password("old-password"));
        }
    }
}
