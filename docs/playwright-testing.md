# Browser tests with Playwright

`keycloak-test-framework-playwright` injects an isolated Playwright browser session next to the Framework's own Selenium support. Use it when a test needs a real browser, per-test isolation, or traces of failures. It works on every runtime of this project (Undertow for Keycloak 15 and Quarkus for 19 to 26).

## Setup

```xml
<dependency>
  <groupId>io.github.wadahiro.keycloak.testframework</groupId>
  <artifactId>keycloak-test-framework-playwright</artifactId>
  <scope>test</scope>
</dependency>
```

The artifact brings Playwright Java with its roughly 230 MB driver bundle, once per Playwright version in `~/.m2`. Playwright downloads the browser build on first use. Nothing else in this project depends on the module, so users who do not add it get none of this. The module is not for Java 11 unit-test modules.

## Writing a test

```java
@KeycloakIntegrationTest
class LoginIT {
    @InjectRealm(config = MyRealm.class) ManagedRealm realm;
    @InjectOidcClient OidcClient app;
    @InjectPlaywright ManagedPlaywright pw;

    @Test
    void login() {
        var flow = app.startLogin();   // logs in with the injected Playwright session
        flow.login("alice", "secret");
        assertNotNull(app.doAccessTokenRequest(flow.awaitAuthorizationResponse().code()).getAccessToken());
    }
}
```

`ManagedPlaywright` owns one browser context. Everything it returns is a plain Playwright object, so the Playwright documentation applies. The browser process is shared by the whole run; the context is created per test.

- **Isolation.** With the default `lifecycle = METHOD` every test gets a fresh context, so no cookies or storage leak. This removes the `logoutAll()` workaround that Selenium tests need for browser state. Server-side sessions are unaffected.
- **Several users.** `pw.newContext()` returns a second, independent context that is traced and closed with the session. `ref` distinguishes several injected sessions.
- **Customising.** `@InjectPlaywright(config = MyConfig.class)` where `MyConfig implements PlaywrightContextConfig` receives Playwright's `NewContextOptions` with this module's defaults applied.
- **Defaults.** Locale `en-US`, time zone UTC, viewport 1280x800, scale factor 1, light colour scheme, reduced motion, HTTPS errors ignored (the Framework certificates are self-signed), action timeout 10 s.
- **URLs.** The context's base URL is the Keycloak base. Prefer absolute URLs such as `realm.getBaseUrl()`, because Keycloak 15 serves under `/auth`.
- **Login without Selenium.** `@InjectOidcClient` (artifact `keycloak-test-framework-auth-oidc`) injects the Framework's OAuth client without a Selenium browser. `app.loginForm().build()` gives the authorization URL, and token, user-info and other back-channel requests are the Framework's. Its `parseLoginResponse()` and page objects read the Selenium driver, so use `AuthorizationResponse` or `app.using(session).startLogin()` instead. A Playwright session and a Selenium session never share cookies.
- **Keycloak 15 console.** The `account-console` client requires PKCE there. Use the OAuth client URL for login flows.
- **Snapshots.** A Playwright session holds no server state, so `@InjectSnapshot` accepts it at any lifecycle (it implements `ClientSideResource`). With `@ResetKeycloakState`, a METHOD session is closed before the restore. When you call `snapshot.restore()` inside a test, call `pw.reset()` first, because single-page consoles keep sending requests that can make the restore fail.
- **Threads.** Playwright objects must be used on the thread that created them. Parallel test execution is not supported.

## Engine-neutral journeys

`keycloak-test-framework-browser` defines `BrowserSession`, the few operations this project's journey helpers need: `navigate`, `currentUrl`, `waitForUrl`, `fill`, `click`, `title`, `text`, `visibleText`, `isVisible`, `waitForVisible`, `clearCookies`, `screenshot` and `unwrap` (selectors are CSS). `OidcAuthentication` and the SAML flow work on it, so the same journey runs on either engine:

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

It is deliberately small. It is for journey helpers, not a third browser API: when a test needs more (locators, tracing, tabs, the Framework's page objects), it calls `flow.browser().unwrap(Page.class)` or `unwrap(ManagedWebDriver.class)` and uses the engine's own API. `AuthorizationResponse` and `KeycloakLogin` live in the same module and work with any session. Note that `clearCookies()` on Selenium only covers the current origin (Playwright clears the whole context), `screenshot()` throws `UnsupportedOperationException` on HtmlUnit, and see below for avoiding an unused Selenium browser.

### Avoiding an unused Selenium browser

- `@InjectSamlClient` and `@InjectOidcClient` log in with the test's Playwright session by default (`browser = BrowserEngine.PLAYWRIGHT`) and start no Selenium browser. Use `browser = BrowserEngine.SELENIUM` for tests that use the Framework's page objects, and `NONE` to drive logins only through `client.using(session)`. Set `playwrightRef` to use a session injected with `@InjectPlaywright(ref = ...)`. A Framework browser method such as `openLoginForm()` needs `SELENIUM`.
- The Framework's `@InjectOAuthClient` always depends on a Selenium `ManagedWebDriver` and cannot be changed here, so a Playwright test should use `@InjectOidcClient`. `OidcClient` is the Framework's `OAuthClient` (a subclass) created without the driver; everything except its browser methods works as before.
- A started Selenium browser is shared by the whole run (its lifecycle is GLOBAL), so the cost of keeping `@InjectOAuthClient` is one idle browser per run, and nothing at all with the default HtmlUnit.
- Playwright's own browser is started only when a test injects `@InjectPlaywright`, once per run.

## Failure artefacts

When a test fails, `target/playwright/<TestClass>/<method>/` receives `trace.zip` (screenshots and DOM snapshots) and `page-<n>.png` for every open page. Passing and aborted tests leave nothing, and a stale directory is removed when the test starts. Open a trace with:

```
mvn exec:java -Dexec.mainClass=com.microsoft.playwright.CLI -Dexec.args="show-trace target/playwright/MyIT/login/trace.zip"
```

Upload `**/target/playwright/` from CI on failure. Failures in `@BeforeAll` happen before a context exists and produce nothing.

To see a flow instead of reading a trace, set `kctf.playwright.video=retain-on-failure` (or `on`). Recordings are `.webm` files in `<TestClass>/<method>/videos/`, one per page, and are removed for tests that pass.

## One-time passwords, passkeys and accessibility

- **OTP.** `KeycloakLogin.configureOtp(session)` completes the "Configure OTP" required action and returns the Base32 secret. `KeycloakLogin.otp(session, secret)` answers the OTP prompt with the current code. For a user created with `UserBuilder.totpSecret("text")`, use `KeycloakLogin.otpFromText(session, "text")`. Keycloak rejects a code it has accepted before, so when the same secret is used twice within 30 seconds the helper waits for the next step. `Totp` (RFC 6238) generates codes for your own flows.
- **Passkeys.** `VirtualAuthenticator.attach(page)` adds a Chromium virtual authenticator (Chrome DevTools Protocol), which answers Keycloak's WebAuthn registration and sign-in without a security key. Attach it before the page asks for a credential and use `credentialCount()` to check the result. The `webauthn-register` and `webauthn-register-passwordless` required actions are disabled by default; enable them through the admin API. `WebAuthnRegistrationIT` covers registration and a passkey as second factor on every tested Keycloak version from 15, and a passkey instead of the password on Keycloak 26.4 and later, where passkeys are part of the standard login.
- **Accessibility.** `Accessibility.assertNoViolations(page)` runs axe-core for WCAG 2.1 A and AA; `Accessibility.violations(page)` returns the rules to filter yourself. axe is an optional dependency: add `com.deque.html.axe-core:playwright` to your test dependencies. The stock login theme of Keycloak 15 to 25 has `color-contrast` and `html-has-lang` findings; Keycloak 26 has none.
- **Single sign-on.** Pages of one context share the session cookie (`pw.newPage()`), contexts do not (`pw.newContext()`). `app.logoutForm().idTokenHint(idToken).build()` logs out through the browser.

## Settings

Read through the Framework's configuration (system properties, environment, `keycloak-test.properties`).

| Key | Default | Meaning |
|---|---|---|
| `kctf.playwright.browser` | `chromium` | `chromium`, `firefox` or `webkit` (only Chromium is tested here) |
| `kctf.playwright.channel` | unset | for example `chrome` to use an installed browser |
| `kctf.playwright.headless` | `true` | `false` opens a window |
| `kctf.playwright.slowMo` | `0` | milliseconds between actions |
| `kctf.playwright.args` | unset | extra launch arguments, comma separated |
| `kctf.playwright.locale` / `.timezone` / `.viewport` | `en-US` / `UTC` / `1280x800` | context defaults |
| `kctf.playwright.ignoreHttpsErrors` | `true` | |
| `kctf.playwright.timeout` | `10000` | default action timeout in ms |
| `kctf.playwright.video` | `off` | `off`, `on`, `retain-on-failure`; recordings go to `<output>/<TestClass>/<method>/videos/` |
| `kctf.playwright.trace` | `retain-on-failure` | `off`, `on`, `retain-on-failure` |
| `kctf.playwright.screenshot` | `only-on-failure` | `off`, `on`, `only-on-failure` |
| `kctf.playwright.output.dir` | `target/playwright` | relative to the module |

## Browser installation and CI

The module never downloads anything itself. If the browser cannot start, the error names the install command. Install only Chromium in CI and cache the browser directory (`~/.cache/ms-playwright` on Linux, `PLAYWRIGHT_BROWSERS_PATH` relocates it) keyed on the Playwright version:

```
mvn exec:java -Dexec.mainClass=com.microsoft.playwright.CLI -Dexec.args="install --with-deps chromium"
```

For offline builds pre-populate the directory and set `PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1`. Playwright supports Debian and Ubuntu on Linux. For visual baselines use the official `mcr.microsoft.com/playwright/java` container pinned by digest, which already contains the browsers; see [visual regression tests](visual-testing.md#reference-environment). The Playwright version is set by `playwright.version` in this project's parent POM and is not managed by the BOM, so you can pin your own.

## Performance

One login round trip (open the authorization URL, fill the form, submit, receive the redirect) against Keycloak 26 on one development machine (macOS, Apple silicon, headless Chromium). Median of 20 runs after 2 warm-up runs, with the server session cleared outside the timed section. Treat the numbers as orders of magnitude, not a benchmark suite.

| Driver | Median | Notes |
|---|---|---|
| HtmlUnit (Selenium) | 39 ms | No real rendering; the Keycloak 26 admin and account consoles do not work |
| Selenium + ChromeDriver | 163 ms | With a 10 ms wait polling interval; Selenium's default 500 ms interval added about 500 ms |
| Playwright | 146 ms | Auto-waiting, no polling interval to tune |

Fixed costs differ more than the per-step cost: `Playwright.create()` takes about 1.5 s after the first run (about 24 s on the first run, while the driver is unpacked), and one browser is shared by the whole run. The per-test context costs milliseconds. In practice Chromium-based drivers are within noise of each other; choose between them for isolation, diagnostics and API, and use HtmlUnit only for pages that need no JavaScript or rendering.
