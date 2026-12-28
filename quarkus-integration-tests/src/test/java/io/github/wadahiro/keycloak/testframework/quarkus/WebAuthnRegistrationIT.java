package io.github.wadahiro.keycloak.testframework.quarkus;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.VirtualAuthenticator;

/**
 * A passkey without hardware: Keycloak's WebAuthn registration and sign-in answered by a Chromium virtual
 * authenticator, as a second factor and as a replacement for the password.
 */
@KeycloakIntegrationTest
public class WebAuthnRegistrationIT {
    @InjectRealm(config = PasskeyRealm.class)
    ManagedRealm realm;

    @InjectOidcClient
    OidcClient app;

    @InjectPlaywright
    ManagedPlaywright pw;

    @Test
    void registerAPasskeyAsARequiredAction() {
        enableRequiredAction("webauthn-register");
        var page = pw.page();
        try (VirtualAuthenticator passkey = VirtualAuthenticator.attach(page)) {
            var flow = app.startLogin();
            flow.login("paula", "secret");
            registerPasskey(page);
            assertTrue(flow.awaitAuthorizationResponse().redirected(), "registration did not complete the login");
            assertEquals(1, passkey.credentialCount(), "the authenticator holds no credential");
        }
    }

    @Test
    void signInWithThePasskeyAsASecondFactor() {
        enableRequiredAction("webauthn-register");
        var page = pw.page();
        try (VirtualAuthenticator passkey = VirtualAuthenticator.attach(page)) {
            var register = app.startLogin();
            register.login("quentin", "secret");
            registerPasskey(page);
            assertTrue(register.awaitAuthorizationResponse().redirected());

            requireWebAuthnAfterThePassword();
            pw.context().clearCookies();
            var again = app.startLogin();
            again.login("quentin", "secret");
            signInWithPasskey(page);
            var result = again.awaitAuthorizationResponse();
            assertTrue(result.redirected(), "the passkey did not complete the sign-in: " + result.error());
        }
    }

    @Test
    void signInWithAPasskeyAloneWithoutAPassword() {
        assumePasskeysReplaceThePassword();
        enableRequiredAction("webauthn-register-passwordless");
        var page = pw.page();
        try (VirtualAuthenticator passkey = VirtualAuthenticator.attach(page)) {
            // The passkey is registered once, while the user can still prove who they are with the password.
            var register = app.startLogin();
            register.login("pat", "secret");
            registerPasskey(page);
            assertTrue(register.awaitAuthorizationResponse().redirected(), "registration did not complete the login");
            assertEquals(1, passkey.credentialCount());

            requirePasskeyInsteadOfThePassword();
            pw.context().clearCookies();
            var again = app.startLogin();
            page.locator("#username").waitFor();
            page.locator("#username").fill("pat");
            page.locator("#kc-login").click();
            page.locator("#authenticateWebAuthnButton").waitFor();
            assertEquals(0, page.locator("#password").count(), "the flow asked for a password");
            signInWithPasskey(page);
            var result = again.awaitAuthorizationResponse();
            assertTrue(result.redirected(), "the passkey alone did not complete the sign-in: " + result.error());
        }
    }

    /**
     * With passkeys enabled on the stock login page, the browser offers a stored passkey by itself (conditional UI) and
     * the virtual authenticator accepts, so the user is signed in without typing or clicking anything.
     */
    @Test
    void aStoredPasskeySignsInWhenTheLoginPageOpens() {
        assumePasskeysReplaceThePassword();
        enableRequiredAction("webauthn-register-passwordless");
        var original = realm.admin().toRepresentation();
        setPasskeysOnTheLoginPage();
        var page = pw.page();
        try (VirtualAuthenticator passkey = VirtualAuthenticator.attach(page)) {
            var register = app.startLogin();
            register.login("nina", "secret");
            registerPasskey(page);
            assertTrue(register.awaitAuthorizationResponse().redirected(), "registration did not complete the login");

            pw.context().clearCookies();
            var result = app.startLogin().awaitAuthorizationResponse();
            assertTrue(result.redirected(), "the passkey did not sign in by itself: " + page.url());
        } finally {
            original.setWebAuthnPolicyPasswordlessPasskeysEnabled(false);
            realm.admin().update(original);
        }
    }

    private void setPasskeysOnTheLoginPage() {
        // Keycloak replaces the WebAuthn policy as a whole, so change the realm's own representation.
        var representation = realm.admin().toRepresentation();
        representation.setWebAuthnPolicyPasswordlessPasskeysEnabled(true);
        representation.setWebAuthnPolicyPasswordlessRequireResidentKey("Yes");
        representation.setWebAuthnPolicyPasswordlessUserVerificationRequirement("required");
        realm.admin().update(representation);
    }

    /** The sign-in button is #authenticateWebAuthnButton; Keycloak 15 gives it no id. */
    private static void signInWithPasskey(com.microsoft.playwright.Page page) {
        page.locator("#authenticateWebAuthnButton, #kc-form-buttons input[type=button]").click();
    }

    /**
     * Presses "Register" and finishes the page. The page may ask for a label after the browser created the credential,
     * or finish at once, so wait for either.
     */
    private void registerPasskey(com.microsoft.playwright.Page page) {
        // The button is #registerWebAuthn; Keycloak 15 names it #registerWebAuthnAIA.
        page.locator("#registerWebAuthn, #registerWebAuthnAIA").click();
        page.waitForFunction("() => { const l = document.querySelector('#authenticatorLabel');"
                + " return (l && l.offsetParent !== null) || location.href.startsWith('" + app.getRedirectUri() + "'); }");
        if (!page.url().startsWith(app.getRedirectUri())) {
            page.locator("#authenticatorLabel").fill("test passkey");
            page.locator("#saveWebAuthn, input[type=submit], button[type=submit]").first().click();
        }
    }

    /** Copies the browser flow and adds the WebAuthn authenticator to its forms subflow as a required step. */
    private void requireWebAuthnAfterThePassword() {
        var flows = realm.admin().flows();
        flows.copy("browser", java.util.Map.of("newName", "browser-webauthn"));
        flows.addExecution("browser-webauthn forms", java.util.Map.of("provider", "webauthn-authenticator"));
        setRequirement("browser-webauthn forms", "webauthn-authenticator", "REQUIRED");
        useBrowserFlow("browser-webauthn");
    }

    /** A browser flow with two required steps: the user name form, then the passwordless WebAuthn authenticator. */
    private void requirePasskeyInsteadOfThePassword() {
        var flows = realm.admin().flows();
        var flow = new org.keycloak.representations.idm.AuthenticationFlowRepresentation();
        flow.setAlias("passkey-only");
        flow.setProviderId("basic-flow");
        flow.setTopLevel(true);
        flow.setBuiltIn(false);
        flows.createFlow(flow).close();
        flows.addExecution("passkey-only", java.util.Map.of("provider", "auth-username-form"));
        flows.addExecution("passkey-only", java.util.Map.of("provider", "webauthn-authenticator-passwordless"));
        setRequirement("passkey-only", "auth-username-form", "REQUIRED");
        setRequirement("passkey-only", "webauthn-authenticator-passwordless", "REQUIRED");
        useBrowserFlow("passkey-only");
    }

    private void setRequirement(String flowAlias, String providerId, String requirement) {
        var flows = realm.admin().flows();
        var execution = flows.getExecutions(flowAlias).stream()
                .filter(e -> providerId.equals(e.getProviderId())).findFirst().orElseThrow();
        org.junit.jupiter.api.Assumptions.assumeTrue(execution.getRequirementChoices().contains(requirement),
                "this Keycloak version does not offer " + requirement + " for " + providerId);
        execution.setRequirement(requirement);
        flows.updateExecutions(flowAlias, execution);
    }

    private void useBrowserFlow(String alias) {
        var representation = new org.keycloak.representations.idm.RealmRepresentation();
        representation.setBrowserFlow(alias);
        realm.admin().update(representation);
    }

    /**
     * Keycloak 26.4 made passkeys part of the standard login. Replacing the password with a passkey is only tested
     * there; the passkey as a second factor works on older versions too.
     */
    private static void assumePasskeysReplaceThePassword() {
        String version = System.getProperty("expected.server.version", "");
        String[] parts = version.split("\\.");
        boolean supported = false;
        try {
            int major = Integer.parseInt(parts[0]);
            int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            supported = major > 26 || (major == 26 && minor >= 4);
        } catch (NumberFormatException ignored) {
            // an unknown version is not tested
        }
        org.junit.jupiter.api.Assumptions.assumeTrue(supported,
                "signing in with a passkey instead of the password is tested from Keycloak 26.4; this server is " + version);
    }

    /** The realm outlives a test; the next one must start with the stock browser flow. */
    @org.junit.jupiter.api.AfterEach
    void restoreTheBrowserFlow() {
        useBrowserFlow("browser");
    }

    /** Registers the required action in the realm if the server lists it only as an available provider, then enables it. */
    private void enableRequiredAction(String alias) {
        var flows = realm.admin().flows();
        org.keycloak.representations.idm.RequiredActionProviderRepresentation action;
        try {
            action = flows.getRequiredAction(alias);
        } catch (jakarta.ws.rs.NotFoundException e) {
            // Keycloak 15 ships the provider but does not register it in a new realm.
            var provider = new org.keycloak.representations.idm.RequiredActionProviderSimpleRepresentation();
            provider.setProviderId(alias);
            provider.setName(alias);
            flows.registerRequiredAction(provider);
            action = flows.getRequiredAction(alias);
        }
        action.setEnabled(true);
        flows.updateRequiredAction(alias, action);
    }

    public static class PasskeyRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.users(
                    UserBuilder.create("paula").password("secret").email("paula@example.org").name("Paula", "Passkey")
                    .requiredActions("webauthn-register"),
                    UserBuilder.create("quentin").password("secret").email("quentin@example.org").name("Quentin", "Passkey")
                            .requiredActions("webauthn-register"),
                    UserBuilder.create("nina").password("secret").email("nina@example.org").name("Nina", "Passkey")
                            .requiredActions("webauthn-register-passwordless"),
                    UserBuilder.create("pat").password("secret").email("pat@example.org").name("Pat", "Passwordless")
                            .requiredActions("webauthn-register-passwordless"));
        }
    }
}
