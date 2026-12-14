package io.github.wadahiro.keycloak.testframework.undertow;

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

    @InjectOidcClient
    OidcClient app;

    @Test
    void resetPasswordLinkArrivesByMailAndWorks() {
        var flow = app.startLogin();
        var browser = flow.browser();
        browser.click("a[href*=\"reset-credentials\"]");
        browser.fill("#username", "alice");
        browser.click("input[type=submit], button[type=submit]");

        Mail reset = mail.awaitMail();
        assertEquals(java.util.List.of("alice@example.test"), reset.to());
        browser.navigate(reset.link("action-token"));

        browser.fill("#password-new", "new-password");
        browser.fill("#password-confirm", "new-password");
        browser.click("input[type=submit], button[type=submit]");

        // Keycloak signs the user in after the update and redirects back to the client.
        var authorization = flow.awaitAuthorizationResponse();
        assertTrue(authorization.redirected(), "Reset flow did not return to the OIDC client");
        assertTrue(app.doAccessTokenRequest(authorization.code()).isSuccess());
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
