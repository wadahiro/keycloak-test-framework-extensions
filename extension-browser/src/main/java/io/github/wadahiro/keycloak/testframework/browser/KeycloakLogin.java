package io.github.wadahiro.keycloak.testframework.browser;

import java.util.Arrays;

/**
 * Keycloak's own login pages (Keycloak 15 to 26), driven through any {@link BrowserSession}.
 *
 * <p>A control is found by the id of the stock theme ({@code #username}, {@code #password}, {@code #otp},
 * {@code #kc-login}) or, when that is not visible, by its form name ({@code username}, {@code password},
 * {@code otp}, {@code login}), so a custom theme that keeps either needs no setup. Keycloak's authenticators read the
 * field names, which themes therefore keep. The button name is only what the stock theme uses: without it, the first
 * submit button that has neither a {@code name} nor a {@code formaction}, in the form that holds the field just filled,
 * is pressed. Named buttons (resend, cancel) are left alone. Of each selector only the first matching element is considered. For any other page, drive it with the {@link BrowserSession}, or with the
 * engine's own API through {@link BrowserSession#unwrap}.</p>
 */
public final class KeycloakLogin {
    private KeycloakLogin() {}

    private static final String[] USERNAME = {"#username", "input[name=username]"};
    private static final String[] PASSWORD = {"#password", "input[name=password]"};
    private static final String[] OTP = {"#otp", "input[name=otp]"};
    private static final String[] SUBMIT = {"#kc-login", "input[name=login]", "button[name=login]"};

    /** Fills the user name and password and submits the form. */
    public static void submit(BrowserSession session, String username, String password) {
        session.fill(find(session, USERNAME), username);
        password(session, password);
    }

    /** Fills the password and submits, for the page that asks for the password alone after another step. */
    public static void password(BrowserSession session, String password) {
        String field = find(session, PASSWORD);
        session.fill(field, password);
        clickSubmit(session, field);
    }

    private static void clickSubmit(BrowserSession session, String field) {
        // A button that carries a name or its own action is a different request (resend, cancel), not the plain submit.
        String form = "form:has(" + field + ") ";
        String plain = ":not([name]):not([formaction])";
        String[] candidates = Arrays.copyOf(SUBMIT, SUBMIT.length + 1);
        candidates[SUBMIT.length] = form + "button:not([type=button]):not([type=reset])" + plain + ", "
                + form + "input[type=submit]" + plain;
        session.click(find(session, candidates));
    }

    /** Waits for the first of {@code candidates}, in that order of preference, to be visible. */
    private static String find(BrowserSession session, String[] candidates) {
        long deadline = System.nanoTime() + BrowserSession.DEFAULT_TIMEOUT.toNanos();
        RuntimeException failure = null;
        do {
            for (String candidate : candidates) {
                try {
                    if (session.isVisible(candidate)) return candidate;
                } catch (RuntimeException e) {
                    failure = e; // the page is being replaced
                }
            }
            try {
                Thread.sleep(25);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        } while (System.nanoTime() < deadline);
        throw new AssertionError("None of " + String.join(", ", candidates) + " was visible within "
                + BrowserSession.DEFAULT_TIMEOUT + " on " + session.currentUrl()
                + ". KeycloakLogin drives Keycloak's own login pages; for a custom theme or screen, use the browser "
                + "session (flow.browser()) or the engine's API (flow.browser().unwrap(Page.class)).", failure);
    }

    /**
     * Fills Keycloak's update-profile / review-profile form ({@code firstName}, {@code lastName}, {@code email}) and
     * submits it. A {@code null} value keeps what the form shows.
     */
    public static void updateProfile(BrowserSession session, String firstName, String lastName, String email) {
        session.waitForVisible("[name=firstName]", BrowserSession.DEFAULT_TIMEOUT);
        if (firstName != null) session.fill("[name=firstName]", firstName);
        if (lastName != null) session.fill("[name=lastName]", lastName);
        if (email != null) session.fill("[name=email]", email);
        session.click("input[type=submit], button[type=submit]");
    }

    /** Clicks the identity-provider button for {@code alias} on the login page ({@code #social-<alias>}). */
    public static void social(BrowserSession session, String alias) {
        session.click("#social-" + alias);
    }

    /**
     * Answers the OTP prompt after the password step: fills {@code #otp} with the current code for {@code base32Secret}
     * and submits. A code this secret has already submitted is never sent twice (see {@link #configureOtp}).
     */
    public static void otp(BrowserSession session, String base32Secret) {
        String field = find(session, OTP);
        session.fill(field, nextCode(base32Secret, Totp.decodeBase32(base32Secret)));
        clickSubmit(session, field);
    }

    /** Like {@link #otp}, for a secret stored as plain text by {@code UserBuilder.totpSecret(String)}. */
    public static void otpFromText(BrowserSession session, String secret) {
        String field = find(session, OTP);
        session.fill(field, nextCode(secret, secret.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        clickSubmit(session, field);
    }

    /**
     * Completes Keycloak's "Configure OTP" required action: switches to manual entry, reads the secret the page shows,
     * confirms with a valid code and submits. Returns the Base32 secret, for the later {@link #otp} calls.
     */
    public static String configureOtp(BrowserSession session) {
        session.waitForVisible("#kc-totp-secret-key, #totp", BrowserSession.DEFAULT_TIMEOUT);
        if (!session.isVisible("#kc-totp-secret-key")) {
            session.click("#mode-manual, a[href*='mode=manual']");
            session.waitForVisible("#kc-totp-secret-key", BrowserSession.DEFAULT_TIMEOUT);
        }
        String secret = session.text("#kc-totp-secret-key").replaceAll("\\s", "");
        session.fill("#totp", nextCode(secret, Totp.decodeBase32(secret)));
        session.click("#saveTOTPBtn, input[type=submit], button[type=submit]");
        return secret;
    }

    private static final java.util.Map<String, String> LAST_CODE = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The current code. Keycloak rejects a code it has accepted before, and older versions (15) do not accept the
     * next step in advance, so when this secret's current code was already submitted the call waits (up to 30 seconds)
     * for the next step instead of sending a code that is bound to fail.
     */
    private static String nextCode(String secretKey, byte[] key) {
        String code = Totp.code(key, java.time.Instant.now());
        if (code.equals(LAST_CODE.get(secretKey))) {
            try {
                Thread.sleep((Totp.secondsRemaining() + 1) * 1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            code = Totp.code(key, java.time.Instant.now());
        }
        LAST_CODE.put(secretKey, code);
        return code;
    }
}
