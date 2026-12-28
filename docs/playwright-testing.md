# Browser tests with Playwright

`keycloak-test-framework-playwright` injects an isolated Playwright browser session next to the Framework's own Selenium support. Use it when a test needs a real browser, per-test isolation, or traces of failures. It works on every runtime of this project (Undertow for Keycloak 15 and Quarkus for 19 to 26).

## Setup

Add `keycloak-test-framework-playwright` as a test dependency (`auth-oidc` and `saml` already bring it). The artifact brings Playwright Java with its roughly 230 MB driver bundle, once per Playwright version in `~/.m2`. Playwright downloads the browser build on first use. Nothing but the modules that drive a browser depends on it, so users who add none of them get none of this. The module is not for Java 11 unit-test modules.

Artifacts, the `ManagedPlaywright` API, the browser install command, failure artefacts and every `kctf.playwright.*` setting are in [the browser login reference](../skills/keycloak-test-framework-extensions/references/browser-login.md).

## Writing a test

[OidcLoginIT](../skills/keycloak-test-framework-extensions/assets/OidcLoginIT.java) is a complete test; the injected client logs in with the test's Playwright session.
`ManagedPlaywright` owns one browser context, and everything it returns is a plain Playwright object, so the Playwright documentation applies. The browser process is shared by the whole run; the context is created per test.
Playwright objects must be used on the thread that created them, so parallel test execution is not supported.
Besides the settings, the context defaults to scale factor 1, a light colour scheme and reduced motion. `app.loginForm().build()` gives the authorization URL when a test navigates there itself.
The context's base URL is the Keycloak base, but prefer absolute URLs such as `realm.getBaseUrl()`, because Keycloak 15 serves under `/auth`. A context from `pw.newContext()` is traced and closed with the session.

- **Isolation.** A fresh context per test means no cookies or storage leak. This removes the `logoutAll()` workaround that Selenium tests need for browser state. Server-side sessions are unaffected.
- **Login without Selenium.** `@InjectOidcClient` injects the Framework's OAuth client without a Selenium browser; token, user-info and other back-channel requests remain the Framework's. A Playwright session and a Selenium session never share cookies.
- **Snapshots.** A Playwright session holds no server state, so `@InjectSnapshot` accepts it at any lifecycle (it implements `ClientSideResource`). With `@ResetKeycloakState`, a METHOD session is closed before the restore. Inside a test, reset the session before restoring, because single-page consoles keep sending requests.

Details are in [Playwright sessions](../skills/keycloak-test-framework-extensions/references/browser-login.md#playwright-sessions).

## Engine-neutral journeys

`keycloak-test-framework-browser` defines `BrowserSession`, the few operations this project's journey helpers need (selectors are CSS). `OidcAuthentication` and the SAML flow work on it, so the same journey runs on either engine:

```java
var flow = app.startLogin();                       // the injected Playwright session
// var flow = app.using(SeleniumBrowserSession.of(driver)).startLogin();   // another session
flow.login("alice", "secret");
var result = flow.awaitAuthorizationResponse();       // redirected(), code(), state(), error()
var tokens = app.doAccessTokenRequest(result.code());
```

For SAML, `samlClient.using(pw.session())` returns a view of the injected client that drives its logins in another session (it shares the assertion consumer service; closing the view does nothing):

```java
var flow = sp.startLogin();   // the injected Playwright session; sp.using(session) binds another one
flow.login("alice", "secret");
var result = flow.awaitResult(30, TimeUnit.SECONDS);
```

It is deliberately small. It is for journey helpers, not a third browser API: when a test needs more (locators, tracing, tabs, the Framework's page objects), it calls `flow.browser().unwrap(...)` and uses the engine's own API. `AuthorizationResponse` and `KeycloakLogin` live in the same module and work with any session. The methods and their per-engine differences are listed [in the reference](../skills/keycloak-test-framework-extensions/references/browser-login.md#custom-themes-and-custom-screens).

### Avoiding an unused Selenium browser

- `@InjectSamlClient` and `@InjectOidcClient` log in with the test's Playwright session by default and start no Selenium browser; [the `browser` attribute](../skills/keycloak-test-framework-extensions/references/browser-login.md#clients-and-login-flows) selects Selenium or none. The browser methods `OidcClient` inherits, such as `doLogin()`, `parseLoginResponse()` and `openLoginForm()`, run in the client's browser, Playwright included; `using(session)` does not change where they run, and with `NONE` they fail.
- The Framework's `@InjectOAuthClient` always depends on a Selenium `ManagedWebDriver` and cannot be changed here, so a Playwright test should use `@InjectOidcClient`. `OidcClient` is the Framework's `OAuthClient` (a subclass) created without the driver.
- A started Selenium browser is shared by the whole run (its lifecycle is GLOBAL), so the cost of keeping `@InjectOAuthClient` is one idle browser per run, and nothing at all with the default HtmlUnit.
- Playwright's own browser is started only when a test uses a Playwright session, once per run.

## Failure artefacts

A failed test leaves a trace and screenshots; passing and aborted tests leave nothing, and a stale directory is removed when the test starts. Video (`.webm`) can be switched on. See [failure artefacts and settings](../skills/keycloak-test-framework-extensions/references/browser-login.md#failure-artefacts-and-settings).

## One-time passwords, passkeys and accessibility

[The reference](../skills/keycloak-test-framework-extensions/references/browser-login.md#otp-mail-codes-and-passkeys) covers OTP and passkeys, and [Playwright sessions](../skills/keycloak-test-framework-extensions/references/browser-login.md#playwright-sessions) covers accessibility checks and single sign-on. `WebAuthnRegistrationIT` covers registration and a passkey as second factor on every tested Keycloak version from 15, and a passkey instead of the password on Keycloak 26.4 and later, where passkeys are part of the standard login. In the accessibility tests here, the stock login theme of Keycloak 26 has no findings.

## Settings

The `kctf.playwright.*` keys are listed in [the reference](../skills/keycloak-test-framework-extensions/references/browser-login.md#failure-artefacts-and-settings). Only Chromium is tested in this repository.

## Browser installation and CI

The module never downloads anything itself. If the browser cannot start, the error names the install command; [the reference](../skills/keycloak-test-framework-extensions/references/browser-login.md#artifacts-and-browser-installation) has the command for a test-scoped dependency, with caching and offline use. Install only Chromium in CI. For visual baselines use the official `mcr.microsoft.com/playwright/java` container pinned by digest, which already contains the browsers; see [visual regression tests](visual-testing.md#reference-environment). The Playwright version is set by `playwright.version` in this project's parent POM and is not managed by the BOM, so you can pin your own.

## Performance

One login round trip (open the authorization URL, fill the form, submit, receive the redirect) against Keycloak 26 on one development machine (macOS, Apple silicon, headless Chromium). Median of 20 runs after 2 warm-up runs, with the server session cleared outside the timed section. Treat the numbers as orders of magnitude, not a benchmark suite.

| Driver | Median | Notes |
|---|---|---|
| HtmlUnit (Selenium) | 39 ms | No real rendering; the Keycloak 26 admin and account consoles do not work |
| Selenium + ChromeDriver | 163 ms | With a 10 ms wait polling interval; Selenium's default 500 ms interval added about 500 ms |
| Playwright | 146 ms | Auto-waiting, no polling interval to tune |

Fixed costs differ more than the per-step cost: `Playwright.create()` takes about 1.5 s after the first run (about 24 s on the first run, while the driver is unpacked), and one browser is shared by the whole run. The per-test context costs milliseconds. In practice Chromium-based drivers are within noise of each other; choose between them for isolation, diagnostics and API, and use HtmlUnit only for pages that need no JavaScript or rendering.
