package io.github.wadahiro.keycloak.testframework.embedded;

import java.util.List;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.realm.UserBuilder;

import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.mail.InjectMailInbox;
import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;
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

    @InjectOidcClient
    OidcClient app;

    @InjectPlaywright
    ManagedPlaywright pw;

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

        pw.session().navigate(verification.link("action-token"));

        assertTrue(emailVerified("carol"));
    }

    @Test
    void resendSendsASecondMailWhoseLinkWorks() {
        register("dave");
        mail.awaitMail();

        pw.session().click("a[href*=\"login-actions\"]");
        // Newer Keycloak releases refuse a resend within 30 seconds of the previous mail, and the interval is not configurable.
        Assumptions.assumeFalse(pw.session().visibleText().contains("must wait"),
                "This Keycloak rate-limits resending the verification mail");
        List<Mail> mails = mail.awaitMails(2, MailInbox.DEFAULT_TIMEOUT);
        assertEquals(2, mails.size());

        pw.session().navigate(mails.get(1).link("action-token"));

        assertTrue(emailVerified("dave"));
    }

    @Test
    void adminSentVerificationLinkVerifiesTheAddress() {
        String userId = realm.admin().users().search("bob").get(0).getId();
        realm.admin().users().get(userId).sendVerifyEmail();
        String link = mail.awaitMail().link("action-token");
        assertFalse(emailVerified("bob"));

        // An admin-sent link first asks the user to confirm that they want to perform the action.
        pw.session().navigate(link);
        pw.session().click("#kc-info-message a");
        assertTrue(emailVerified("bob"));
    }

    private void register(String username) {
        var browser = app.startLogin().browser();
        browser.click("#kc-registration a");
        String email = username + "@example.test";
        browser.fill("#firstName", "First");
        browser.fill("#lastName", "Last");
        browser.fill("#email", email);
        browser.fill("#username", username);
        // Newer Keycloak releases may not ask for a password on the registration form.
        if (browser.isVisible("#password")) {
            browser.fill("#password", "password-1");
            browser.fill("#password-confirm", "password-1");
        }
        browser.click("input[type=submit], button[type=submit]");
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
