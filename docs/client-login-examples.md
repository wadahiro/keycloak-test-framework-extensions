# Testing browser login flows

These APIs are intentionally Keycloak test helpers, not general-purpose OIDC or SAML client libraries. Their purpose is to exercise Keycloak realm/client/user configuration and custom Keycloak SPIs through a real browser authentication flow.
This guide explains how the pieces fit and where their limits are. The artifacts, annotation attributes, API, settings and traps are in [the browser login reference](../skills/keycloak-test-framework-extensions/references/browser-login.md); complete tests are [OidcLoginIT](../skills/keycloak-test-framework-extensions/assets/OidcLoginIT.java) and [SamlLoginIT](../skills/keycloak-test-framework-extensions/assets/SamlLoginIT.java). For Maven setup, see [Getting started](getting-started.md).

| Journey | Entry point | Completion/assertion |
| --- | --- | --- |
| Browser login, custom authentication screens, Required Actions | `InteractiveAuthenticationFlow.browser()` | Protocol-specific OIDC or SAML result |
| Registration and password reset | Start browser login, then follow configured registration/reset links | Assert user state and finish the OIDC/SAML callback when applicable |
| Brokered login | Start app-facing OIDC/SAML login; a local external IdP fixture answers the broker redirect | Assert mapped user data and `BrokerIdentityLinks` |
| Direct Grant | Framework `OAuthClient.doPasswordGrantRequest(...)` | Assert token response and user info; no browser is involved |
| Service account/client credentials | Framework `OAuthClient` client-credentials grant helper | Assert service-account token and roles; no browser is involved |
| OIDC logout | Framework OIDC logout helper | Assert the protocol result and application session separately |

The shared flow interface standardizes browser access, not protocol results or client setup.
OIDC continues to use the Framework's `OAuthClient` and token APIs.
SAML uses the extension's `SamlClient` and validated assertion result.
Both expose the same engine-neutral `BrowserSession` (`navigate`, `currentUrl`, `waitForUrl`, `fill`, `click`, `unwrap`) so tests can interact with pages and redirects without assuming a fixed screen sequence. A session runs on Selenium (`SeleniumBrowserSession.of(managedWebDriver)`) or on Playwright (`PlaywrightBrowserSession.of(managedPlaywright)`). `samlClient.using(session)` binds an injected SAML client to another session. Code that needs the Framework's page objects calls `flow.browser().unwrap(ManagedWebDriver.class)`.

## OIDC

`@InjectOidcClient` injects the Framework's `OAuthClient` (as an `OidcClient`) for the realm, so the Framework's token APIs stay as they are. It logs in with the test's Playwright session by default; the adapter shares browser-flow interaction with SAML.
See [OidcLoginIT](../skills/keycloak-test-framework-extensions/assets/OidcLoginIT.java) for a complete login and [clients and login flows](../skills/keycloak-test-framework-extensions/references/browser-login.md#clients-and-login-flows) for the options, including when to keep `@InjectOAuthClient`.
Configure the OAuth client and test user with the Framework's `ClientConfig` and `UserConfig` interfaces.
To run the same login through a reverse proxy that adds request headers or reports a client address, set `oauth.baseUrl(proxy.getBaseUrl())` on an injected front proxy; see [testing behind a reverse proxy](front-proxy-testing.md).

## SAML

By default, `@InjectSamlClient` creates a temporary SAML client, reads the realm's IdP metadata, generates a Redirect-binding AuthnRequest, runs the browser login, receives the POST-binding response on a local dynamic-port ACS, and validates the response signature and protocol fields before exposing the result.
[SamlLoginIT](../skills/keycloak-test-framework-extensions/assets/SamlLoginIT.java) is a complete test; [the reference](../skills/keycloak-test-framework-extensions/references/browser-login.md#saml) describes the result and the client options.

For custom authenticators, OTP/WebAuthn, consent, required actions, or custom login themes, use the interactive API and drive the screens through `flow.browser()` before inspecting the protocol result.
The flow helper does not assume a fixed sequence of screens; the test drives each expected step and waits for the final protocol response.
Registration and password reset are browser journeys that begin from Keycloak's login UI; follow the configured links and pages rather than assuming identical markup across themes.
For reset links delivered by email, configure the Framework test email server and inspect the message there.
Configure realm flows, required actions, users, and custom SPI through managed resources or the Keycloak Admin API.

Direct Grant is a separate OAuth request, not a browser journey.
The Framework's `doPasswordGrantRequest(username, password)` exercises the realm's Direct Grant flow; it cannot test browser authenticators, registration, password reset, themes, or user interaction.
Use browser login for those requirements.

### Existing SAML clients from realm JSON

A realm imported from JSON usually already contains its SAML clients, with their own entity IDs, ACS URLs, signing settings, NameID formats, and mappers.
Logging in through such a client, instead of a temporary one, tests that configuration: the extension changes only the redirect URIs and the POST assertion consumer URL, and restores both.
See [SAML](../skills/keycloak-test-framework-extensions/references/browser-login.md#saml) for `clientId`.

### IdP-initiated login

The extension also drives the client's IdP-initiated SSO URL, `/realms/{realm}/protocol/saml/clients/{name}` where the name is its `saml_idp_initiated_sso_url_name` attribute ("IdP-Initiated SSO URL name" in the admin console), and validates the unsolicited response like an SP-initiated one, except that there is no `InResponseTo` to match.
`result.relayState()` returns the RelayState Keycloak sent: the value passed to `startIdpInitiatedLogin(relayState)`, otherwise the client's `saml_idp_initiated_sso_relay_state`, or `null` when there is none.
A second login in the same browser reuses Keycloak's SSO session and skips the login form; to show it again, end the user's sessions first, for example with `realm.admin().users().get(userId).logout()`.
The calls are in [the reference](../skills/keycloak-test-framework-extensions/references/browser-login.md#saml).
See `SamlExistingClientIT` in the integration-test modules for both flows against a client imported from realm JSON.

### SAML limitations

The test SP does not sign AuthnRequests.
SP-initiated login therefore fails for a client that requires client signatures (`saml.client.signature`); use IdP-initiated login for such a client, since it sends no request.
Every response must be signed at the response level, the assertion level, or both; the signature is validated against the realm's published signing certificate.
SAML logout and encrypted assertions are outside the scope of this API.

This helper validates the assertion before returning identity data, but it does not implement an application's session, authorization policy, or full production SP behavior. For application acceptance tests, run the application/SP stack and assert its own authenticated session and authorization decisions.

For broker tests where Keycloak redirects to an external OIDC or SAML IdP, see the [broker authentication test guide](broker-testing-design.md). It covers deterministic IdP fixtures, first/post broker flows, mappers, and federated identity link assertions.

Device Authorization Grant and CIBA are non-browser journeys that can be added as protocol-specific APIs later. Account-console initiated actions and logout are adjacent journeys; test them explicitly when they are part of the realm requirements. They do not change the shared browser-flow contract.

## Custom themes and custom screens

The login helpers find a control by the stock theme's id or, failing that, by its form name, because Keycloak's authenticators read the field names and themes therefore keep them. A custom theme that keeps either needs nothing.
Anything else is the test's to drive, with CSS selectors on either engine or Playwright's own locators; there is deliberately no setting to remap selectors.
The same code works for OIDC and SAML, because both flows are an `InteractiveAuthenticationFlow`.
The reference shows [custom screens](../skills/keycloak-test-framework-extensions/references/browser-login.md#custom-themes-and-custom-screens) and [one-time codes and passkeys](../skills/keycloak-test-framework-extensions/references/browser-login.md#otp-mail-codes-and-passkeys). Worked examples follow.

With Playwright locators on a theme with its own labels:

```java
var page = flow.browser().unwrap(Page.class);
page.getByLabel("Login ID").fill("alice");
page.getByLabel("Password").fill("secret");
page.getByRole(AriaRole.BUTTON, new Page.GetByRoleOptions().setName("Sign in")).click();
```

A one-time code sent by mail from your own authenticator (`@InjectMailInbox MailInbox mail`; the selectors and the pattern are your screen's and your mail's):

```java
flow.login("alice", "secret");
flow.browser().waitForVisible("#code", BrowserSession.DEFAULT_TIMEOUT);   // the mail has been sent
var code = Pattern.compile("\\b\\d{6}\\b").matcher(mail.awaitMail().text());
assertTrue(code.find());
flow.browser().fill("#code", code.group());
flow.browser().click("#verify");
```

A stored passkey, with passkeys enabled on the realm (Keycloak 26.4 and later), signs in as soon as the login page opens:

```java
try (var passkey = VirtualAuthenticator.attach(pw.page())) {
    // ... register the passkey, then sign out ...
    var result = app.startLogin().awaitAuthorizationResponse();   // nothing typed, nothing clicked
}
```


## Broker mapper and flow checks

Use the protocol-specific fixture only for the external IdP response.
Configure the IdP, mapper, and broker flow with Keycloak's Admin API, then start the normal app-facing OIDC or SAML login.

```java
IdentityProviderMapperRepresentation mapper = new IdentityProviderMapperRepresentation();
mapper.setName("department-claim-to-user-attribute");
mapper.setIdentityProviderMapper("oidc-user-attribute-idp-mapper");
mapper.setConfig(Map.of(
        "syncMode", "IMPORT",
        "claim", "department",
        "user.attribute", "firstName"));
realm.admin().identityProviders().get("partner").addMapper(mapper).close();

idp.nextLogin(OidcIdentity.subject("directory-42")
        .claim("preferred_username", "alice")
        .claim("department", "engineering"));

var flow = oauth.startLogin();
KeycloakLogin.social(flow.browser(), "partner");
// Drive any profile review, custom authenticator, consent, or required-action pages here.
var authorization = flow.awaitAuthorizationResponse();
assertTrue(authorization.redirected());

var user = realm.admin().users().search("alice").get(0);
assertEquals("engineering", user.getFirstName());
assertEquals("directory-42", BrokerIdentityLinks.forRealm(realm)
        .findByUsername("alice").identityProvider("partner").orElseThrow().externalUserId());
```

For a custom first broker login flow, copy the realm's default flow with `realm.admin().flows().copy(...)`, give it a test-specific alias, and pass that alias to `IdentityProviderBuilder.firstBrokerLoginFlowAlias(...)`.
For a post broker login check, set `postBrokerLoginFlowAlias(...)` and use an already-linked local user so the test exercises the returning-user path.
The OIDC integration example maps the external `department` claim to the built-in `firstName` property and completes the resulting `VERIFY_PROFILE` required action before checking the final user.
See `OidcPostBrokerFlowIT` for a complete example that submits credentials on the additional authenticator screen before validating the client response.

The integration examples use a local OIDC or SAML IdP fixture and a real browser.
The browser remains in the Keycloak flow while the fixture answers the external IdP request, so it can exercise both broker configuration and intermediate Keycloak UI steps.
