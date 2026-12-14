package io.github.wadahiro.keycloak.testframework.undertow;

import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.oauth.OAuthClient;
import org.keycloak.testframework.oauth.annotations.InjectOAuthClient;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.realm.UserBuilder;
import org.keycloak.testframework.ui.annotations.InjectPage;
import org.keycloak.testframework.ui.annotations.InjectWebDriver;
import org.keycloak.testframework.ui.page.LoginPage;
import org.keycloak.testframework.ui.page.RegisterPage;
import org.keycloak.testframework.ui.page.VerifyEmailPage;
import org.keycloak.testframework.ui.webdriver.ManagedWebDriver;

import io.github.wadahiro.keycloak.testframework.mail.InjectMailInbox;
import io.github.wadahiro.keycloak.testframework.mail.Mail;
import io.github.wadahiro.keycloak.testframework.mail.MailInbox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Email verification driven through the in-memory SMTP server. Assertions use the mail and the admin API rather than
 * page ids, because the Framework's page ids only exist in the newer login themes.
 */
@KeycloakIntegrationTest
public class MailVerifyEmailIT {
    @InjectRealm(config = VerifyRealm.class)
    ManagedRealm realm;

    @InjectMailInbox
    MailInbox mail;

    @InjectOAuthClient
    OAuthClient app;

    @InjectPage
    LoginPage loginPage;

    @InjectPage
    RegisterPage registerPage;

    @InjectPage
    VerifyEmailPage verifyEmailPage;

    @InjectWebDriver
    ManagedWebDriver browser;

    @BeforeEach
    void endLeftoverSessions() {
        // An earlier test may have left an SSO session, which would skip the login and registration pages.
        realm.admin().logoutAll();
    }

    @Test
    void selfRegistrationSendsAVerificationLinkThatVerifiesTheAddress() {
        register("carol");

        Mail verification = mail.awaitMail();
        assertEquals(List.of("carol@example.test"), verification.to());
        assertFalse(emailVerified("carol"));

        browser.driver().navigate().to(verification.link("action-token"));

        assertTrue(emailVerified("carol"));
    }

    @Test
    void resendSendsASecondMailWhoseLinkWorks() {
        register("dave");
        mail.awaitMail();

        verifyEmailPage.clickResendEmail();
        // Newer Keycloak releases refuse a resend within 30 seconds of the previous mail, and the interval is not configurable.
        Assumptions.assumeFalse(browser.driver().getPageSource().contains("must wait"),
                "This Keycloak rate-limits resending the verification mail");
        List<Mail> mails = mail.awaitMails(2, MailInbox.DEFAULT_TIMEOUT);
        assertEquals(2, mails.size());

        browser.driver().navigate().to(mails.get(1).link("action-token"));

        assertTrue(emailVerified("dave"));
    }

    @Test
    void adminSentVerificationLinkVerifiesTheAddress() {
        String userId = realm.admin().users().search("bob").get(0).getId();
        realm.admin().users().get(userId).sendVerifyEmail();
        String link = mail.awaitMail().link("action-token");
        assertFalse(emailVerified("bob"));

        // An admin-sent link first asks the user to confirm that they want to perform the action.
        browser.driver().navigate().to(link);
        browser.driver().findElement(org.openqa.selenium.By.cssSelector("#kc-info-message a")).click();
        assertTrue(emailVerified("bob"));
    }

    private void register(String username) {
        app.openLoginForm();
        BrowserPageAssertions.waitForLoginForm(browser);
        loginPage.clickRegister();
        String email = username + "@example.test";
        // Newer Keycloak releases may not ask for a password on the registration form.
        if (registerPage.isPasswordPresent()) {
            registerPage.register("First", "Last", email, username, "password-1", "password-1");
        } else {
            registerPage.registerWithoutPassword("First", "Last", email, username);
        }
    }

    private boolean emailVerified(String username) {
        return Boolean.TRUE.equals(realm.admin().users().search(username).get(0).isEmailVerified());
    }

    static class VerifyRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.registrationAllowed(true).verifyEmail(true).users(UserBuilder.create("bob")
                    .name("Bob", "Example").email("bob@example.test").emailVerified(false).password("bob-password"));
        }
    }
}
