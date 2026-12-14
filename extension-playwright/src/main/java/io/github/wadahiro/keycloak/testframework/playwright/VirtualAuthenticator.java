package io.github.wadahiro.keycloak.testframework.playwright;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.microsoft.playwright.CDPSession;
import com.microsoft.playwright.Page;

/**
 * A software WebAuthn authenticator for tests (a passkey without a security key or a biometric prompt), driven through
 * the Chrome DevTools Protocol. Chromium only: {@link #attach} throws on Firefox and WebKit.
 *
 * <p>It belongs to one page's browser context. Create it before the page asks for a credential:
 * <pre>{@code
 * try (VirtualAuthenticator passkey = VirtualAuthenticator.attach(pw.page())) {
 *     // register or sign in with WebAuthn; the authenticator answers by itself
 *     assertEquals(1, passkey.credentialCount());
 * }
 * }</pre>
 */
public final class VirtualAuthenticator implements AutoCloseable {
    private final CDPSession cdp;
    private final String authenticatorId;

    private VirtualAuthenticator(CDPSession cdp, String authenticatorId) {
        this.cdp = cdp;
        this.authenticatorId = authenticatorId;
    }

    /**
     * Adds a CTAP2 platform authenticator that stores resident keys, verifies the user and approves every request
     * immediately, which is what a passkey sign-in needs.
     */
    public static VirtualAuthenticator attach(Page page) {
        return attach(page, true);
    }

    /**
     * @param residentKey whether the authenticator stores discoverable credentials (passkeys); a second-factor only
     *                    authenticator does not need to.
     */
    public static VirtualAuthenticator attach(Page page, boolean residentKey) {
        if (!"chromium".equals(page.context().browser().browserType().name())) {
            throw new IllegalStateException("Virtual WebAuthn authenticators need Chromium (kctf.playwright.browser=chromium)");
        }
        CDPSession cdp = page.context().newCDPSession(page);
        cdp.send("WebAuthn.enable");
        JsonObject options = new JsonObject();
        options.addProperty("protocol", "ctap2");
        options.addProperty("transport", "internal");
        options.addProperty("hasResidentKey", residentKey);
        options.addProperty("hasUserVerification", true);
        options.addProperty("isUserVerified", true);
        options.addProperty("automaticPresenceSimulation", true);
        JsonObject params = new JsonObject();
        params.add("options", options);
        JsonObject result = cdp.send("WebAuthn.addVirtualAuthenticator", params);
        return new VirtualAuthenticator(cdp, result.get("authenticatorId").getAsString());
    }

    /** The credentials the authenticator holds. */
    public JsonArray credentials() {
        JsonObject params = new JsonObject();
        params.addProperty("authenticatorId", authenticatorId);
        return cdp.send("WebAuthn.getCredentials", params).getAsJsonArray("credentials");
    }

    public int credentialCount() {
        return credentials().size();
    }

    @Override
    public void close() {
        try {
            JsonObject params = new JsonObject();
            params.addProperty("authenticatorId", authenticatorId);
            cdp.send("WebAuthn.removeVirtualAuthenticator", params);
            cdp.detach();
        } catch (RuntimeException ignored) {
            // the context may already be closed at the end of a test
        }
    }
}
