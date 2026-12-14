package io.github.wadahiro.keycloak.testframework.embedded;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.realm.UserBuilder;

import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.browser.KeycloakLogin;
import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;

/** One-time-password flows in a real browser: answering an OTP prompt, and configuring OTP as a required action. */
@KeycloakIntegrationTest
public class TotpLoginIT {
    private static final String PROVISIONED_SECRET = "totp-test-secret-0123";

    @InjectRealm(config = OtpRealm.class)
    ManagedRealm realm;

    @InjectOidcClient
    OidcClient app;

    @InjectPlaywright
    ManagedPlaywright pw;

    @Test
    void userWithAnOtpCredentialAnswersTheOtpPrompt() {
        var flow = app.startLogin();
        flow.login("olga", "secret");
        KeycloakLogin.otpFromText(pw.session(), PROVISIONED_SECRET);
        var result = flow.awaitAuthorizationResponse();
        assertTrue(result.redirected(), "authorization error: " + result.error());
        assertNotNull(app.doAccessTokenRequest(result.code()).getAccessToken());
    }

    @Test
    void aWrongCodeIsRejected() {
        var flow = app.startLogin();
        flow.login("olga", "secret");
        var session = pw.session();
        session.waitForVisible("#otp", io.github.wadahiro.keycloak.testframework.browser.BrowserSession.DEFAULT_TIMEOUT);
        session.fill("#otp", "000000");
        session.click("#kc-login");
        session.waitForVisible("#otp", io.github.wadahiro.keycloak.testframework.browser.BrowserSession.DEFAULT_TIMEOUT);
        assertFalse(session.currentUrl().startsWith(app.getRedirectUri()), "a wrong code must not complete the login");
    }

    @Test
    void configureOtpAsARequiredActionThenLogInWithIt() {
        var flow = app.startLogin();
        flow.login("otto", "secret");
        String secret = KeycloakLogin.configureOtp(pw.session());
        assertTrue(flow.awaitAuthorizationResponse().redirected(), "the required action did not complete the login");

        // The credential now exists: a fresh browser session must be asked for the code.
        pw.reset();
        var again = app.startLogin();
        again.login("otto", "secret");
        KeycloakLogin.otp(pw.session(), secret);
        var result = again.awaitAuthorizationResponse();
        assertTrue(result.redirected(), "authorization error: " + result.error());
    }

    public static class OtpRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.users(
                    UserBuilder.create("olga").password("secret").email("olga@example.org").name("Olga", "Otp")
                            .totpSecret(PROVISIONED_SECRET),
                    UserBuilder.create("otto").password("secret").email("otto@example.org").name("Otto", "Setup")
                            .requiredActions("CONFIGURE_TOTP"));
        }
    }
}
