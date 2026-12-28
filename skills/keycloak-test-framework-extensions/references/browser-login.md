# Browser login (OIDC and SAML)

Real-browser login, required actions, registration, password reset and OTP.

Complete tests: [OidcLoginIT](../assets/OidcLoginIT.java) and [SamlLoginIT](../assets/SamlLoginIT.java). The POMs in [setup](setup.md) include their artifacts.

Contents: [install](#artifacts-and-browser-installation), [clients](#clients-and-login-flows), [SAML](#saml), [custom screens](#custom-themes-and-custom-screens), [OTP](#otp-mail-codes-and-passkeys), [Playwright](#playwright-sessions), [settings](#failure-artefacts-and-settings).

## Artifacts and browser installation

Artifacts are `keycloak-test-framework-<name>`, group and package prefix `io.github.wadahiro.keycloak.testframework`.

Use `auth-oidc` (package `.auth`) or `saml` (`.saml`); each brings `browser` (`.browser`) and `playwright` (`.playwright`).

Playwright brings a driver bundle of about 230 MB into `~/.m2` and downloads browsers on first use; it is not for Java 11 unit-test modules.
To install the browser and its system libraries beforehand, as in CI, run:

```sh
mvn exec:java -Dexec.classpathScope=test -Dexec.mainClass=com.microsoft.playwright.CLI -Dexec.args="install --with-deps chromium"
```

Browsers land in `~/.cache/ms-playwright` (Linux; `PLAYWRIGHT_BROWSERS_PATH` moves it): cache it in CI.
Offline, pre-fill it and set `PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1`.
On Linux, Playwright supports Debian and Ubuntu.

## Clients and login flows

`@InjectOidcClient OidcClient` is the Framework's `OAuthClient` without the Selenium driver; token and user-info requests are the Framework's.
`@InjectSamlClient SamlClient` creates a temporary SAML client and returns a validated result. Both log in with the test's Playwright session, without declaring `@InjectPlaywright`.

| Annotation attribute | Default | Meaning |
| --- | --- | --- |
| `config` | A default client | A `ClientConfig` for the client that is created |
| `ref` | `""` | A second client; added to the client ID as `-<ref>` |
| `browser` | `BrowserEngine.PLAYWRIGHT` | Or `SELENIUM` (Framework page objects), `NONE` (only `using(session)`) |
| `playwrightRef` | `""` | The `@InjectPlaywright(ref = ...)` session to use |
| `clientId` (SAML) | `""` | Use a client that already exists in the realm |

A login is `startLogin()`, `flow.login(user, password)`, then `awaitAuthorizationResponse()` (OIDC) or `awaitResult(30, TimeUnit.SECONDS)` (SAML).

- Both flows are an `InteractiveAuthenticationFlow` (`login`, `browser()`), so one sign-in helper serves OIDC and SAML.
- `awaitAuthorizationResponse()` does not throw on timeout: check `redirected()`, then `code()`, `state()`, `error()`, `errorDescription()`.
- `doLogin(user, password)` is the short path. It and `OidcClient`'s other Framework browser methods (`loginForm().doLogin`, `openLogoutForm`) run in the client's browser.
- `OidcClient.doLogin` throws `AssertionError` after a wrong password, or when already signed in (use `loginForm().doLoginWithCookie()`).
- `form_post` response modes and the Framework's page objects need `browser = SELENIUM`; `@InjectOAuthClient` always uses Selenium.
- Direct Grant (`doPasswordGrantRequest`) runs no browser, so it cannot test browser authenticators, themes or required actions.
- `client.using(session).startLogin()` logs in with another `BrowserSession`; `app.startLogin(session)` does the same for OIDC.
- Keycloak 15 requires PKCE for the `account-console` client; use the test client for login flows.

For logout, open `app.logoutForm().idTokenHint(idToken).build()`. For registration and password reset, start a login and follow the links on the page; read reset mails as in [mail](mail.md).
For consent, after `flow.login`, wait for `#kc-login`, assert on `browser.visibleText()` and click it ("Yes"), then read the result.
To log in through a reverse proxy, see [proxy](proxy.md).

## SAML

The temporary client (`saml-test-client`) sends an unsigned Redirect-binding AuthnRequest, receives the response on a local ACS, and requires a signed response and assertion.
`doLogin` and `awaitResult` return a `SamlLoginResult`: `nameId()`, `nameIdFormat()`, `sessionIndex()`, `responseId()`, `attributes()`, `relayState()`.

For a client the realm already defines, for example from `@InjectRealm(fromJson = ...)`, set its entity ID: `@InjectSamlClient(clientId = "https://sp.example.test/saml/metadata")`.
The extension adds its ACS URL to the redirect URIs and sets it as `saml_assertion_consumer_url_post`, then restores both on close.
Nothing else changes, so the realm's signing, NameID and mapper settings are what gets tested. `config` cannot be combined with `clientId`.

IdP-initiated login uses the client's `saml_idp_initiated_sso_url_name` (set in the realm, or with `ClientConfig` for a temporary client):
`startIdpInitiatedLogin()`, or `startIdpInitiatedLogin(relayState)`, then `login` and `awaitResult` as above; `doIdpInitiatedLogin(user, password)` is the short path.

- A client that requires client signatures (`saml.client.signature`) fails on SP-initiated login; use IdP-initiated login.
- SAML logout and encrypted assertions are not supported.
- Between logins in one browser, log the user out through the admin API, or SSO skips the login form.

## Custom themes and custom screens

`flow.login`, `doLogin` and `KeycloakPages.login(page, user, password)` drive Keycloak's login pages.
They find a control by the stock id or the form name (`username`, `password`, `otp`, `login`), so a theme that keeps either needs nothing.
For other names or a custom authenticator there is no setting; drive the screen yourself:

```java
var browser = flow.browser();
browser.fill("#loginId", "alice");                  // CSS selectors, either engine
browser.fill("#secret", "password");
browser.click("#sign-in");

var page = browser.unwrap(Page.class);              // or use Playwright locators
```

For a user-name-only first screen, submit it, then call `KeycloakLogin.password(browser, password)`.
`fill` and `click` failures throw `AssertionError` with the URL.

`BrowserSession` also has `navigate`, `currentUrl`, `title`, `value`, `text`, `visibleText`, `isVisible` (no wait), `waitForUrl(predicate, duration)`, `waitForVisible(css, duration)`,
`clearCookies` (Selenium: current origin only) and `screenshot` (not on HtmlUnit). On Selenium, `unwrap(ManagedWebDriver.class)` gives the driver.
`AuthorizationResponse.await(session, redirectUri)` or `.parse(url)` reads an authorization response in any session.

## OTP, mail codes and passkeys

| `KeycloakLogin` (static, first argument a `BrowserSession`) | |
| --- | --- |
| `submit(s, user, password)`, `password(s, password)` | Login form, or the password screen alone |
| `otp(s, base32Secret)`, `otpFromText(s, secret)` | Answer the OTP prompt; the second for `UserBuilder.totpSecret("text")` |
| `configureOtp(s)` | Complete "Configure OTP"; returns the Base32 secret |
| `updateProfile(s, first, last, email)`, `social(s, alias)` | Profile form (`null` keeps a value); identity provider button |

Keycloak rejects a code it has accepted before, so reusing a secret within 30 seconds makes the helper wait. `Totp.codeFromBase32` and `codeFromText` compute codes.

For a code your authenticator sends by mail or SMS, wait for its input field (it is then sent), take the code from `mail.awaitMail().text()` ([mail](mail.md)) or your fake gateway, then `fill` and `click`.

`VirtualAuthenticator.attach(page)` adds a software passkey (Chromium only); attach it before the page asks and check `credentialCount()`.
The `webauthn-register` and `webauthn-register-passwordless` required actions are disabled by default; enable them through the admin API.
The passkey button is `#authenticateWebAuthnButton` (no id on Keycloak 15).
From 26.4 with passkeys enabled, a stored passkey signs in as soon as the login page opens, so do not keep one attached in a password test.

## Playwright sessions

`@InjectPlaywright ManagedPlaywright pw` gives the test the session the clients use.
`lifecycle` is `METHOD` by default (no cookies carry over), `CLASS` is allowed (cleared after each test) and `GLOBAL` is rejected.

It has `page()`, `newPage()`, `context()` (plain Playwright objects, sharing the single sign-on cookie), `newContext()` (a second user),
`session()` (a `BrowserSession`) and `reset()`.

`@InjectPlaywright(config = MyConfig.class)` with `MyConfig implements PlaywrightContextConfig` changes `Browser.NewContextOptions`.
Build URLs from `realm.getBaseUrl()` (Keycloak 15 serves under `/auth`). Parallel execution is not supported.
With snapshots, call `pw.reset()` before `snapshot.restore()` inside a test, or open consoles can make the restore fail.

`Accessibility.assertNoViolations(page)` (or `violations(page)`) checks WCAG 2.1 A and AA; add the test dependency `com.deque.html.axe-core:playwright`.
The stock login theme of Keycloak 15 to 25 has `color-contrast` and `html-has-lang` findings.

## Failure artefacts and settings

A failed test leaves `trace.zip` and `page-<n>.png` in `target/playwright/<TestClass>/<method>/`; upload `**/target/playwright/` from CI.
Failures in `@BeforeAll` leave nothing. To open a trace, run the [install](#artifacts-and-browser-installation) command with `-Dexec.args="show-trace <path to trace.zip>"`.

Set these as system properties, environment variables or in `keycloak-test.properties`.

| Key (`kctf.playwright.` +) | Default; other values |
| --- | --- |
| `browser`, `channel` | `chromium` (`firefox`, `webkit`); unset (`chrome` uses an installed one) |
| `headless`, `slowMo`, `args` | `true`; `0` ms; unset (comma separated) |
| `locale`, `timezone`, `viewport` | `en-US`, `UTC`, `1280x800` |
| `ignoreHttpsErrors`, `timeout` | `true`; `10000` ms per action |
| `trace`, `video` | `retain-on-failure`, `off` (`off`, `on`, `retain-on-failure`) |
| `screenshot` | `only-on-failure` (`off`, `on`) |
| `output.dir` | `target/playwright`, relative to the module; videos go to `<Class>/<method>/videos/` |
