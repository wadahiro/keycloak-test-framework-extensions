# Testing browser login flows

These APIs are intentionally Keycloak test helpers, not general-purpose OIDC or SAML client libraries. Their purpose is to exercise Keycloak realm/client/user configuration and custom Keycloak SPIs through a real browser authentication flow.
The dependency examples omit versions because they are managed by the extensions BOM; see [Getting started](getting-started.md) for Maven setup.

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

`@InjectOidcClient` injects the Framework's `OAuthClient` (as an `OidcClient`) for the realm. It logs in with the test's Playwright session by default; token, user-info and other back-channel requests are the Framework's.

```java
@KeycloakIntegrationTest
class OidcBrowserLoginIT {
    @InjectUser(config = LoginUser.class)
    ManagedUser user;

    @InjectOidcClient(config = LoginClient.class)
    OidcClient oidc;

    @Test
    void configuredAuthenticatorReturnsTheAuthenticatedUser() {
        var flow = oidc.startLogin();
        flow.login(user.getUsername(), user.getPassword());
        var authorization = flow.awaitAuthorizationResponse();
        assertTrue(authorization.redirected());
        var tokens = oidc.doAccessTokenRequest(authorization.code());
        assertTrue(tokens.isSuccess(), tokens.getErrorDescription());
        var userInfo = oidc.doUserInfoRequest(tokens.getAccessToken());
        assertEquals(user.getUsername(), userInfo.getUserInfo().getPreferredUsername());
    }
}
```

Use `@InjectOAuthClient` with the Framework's `@InjectWebDriver` instead, or `browser = BrowserEngine.SELENIUM`, when a test needs the Framework's page objects.

Add `io.github.wadahiro.keycloak.testframework:keycloak-test-framework-auth-oidc` (which brings the Framework OAuth module) as a test dependency.
Configure the OAuth client and test user with the Framework's `ClientConfig` and `UserConfig` interfaces.
The adapter shares browser-flow interaction with SAML while preserving the Framework's OIDC token APIs.
To run the same login through a reverse proxy that adds request headers or reports a client address, set `oauth.baseUrl(proxy.getBaseUrl())` on an injected front proxy; see [testing behind a reverse proxy](front-proxy-testing.md).

## SAML

Add `io.github.wadahiro.keycloak.testframework:keycloak-test-framework-saml` as a test dependency.
By default, `@InjectSamlClient` creates a temporary SAML client, reads the realm's IdP metadata, generates a Redirect-binding AuthnRequest, runs the browser login, receives the POST-binding response on a local dynamic-port ACS, and validates the response signature and protocol fields before exposing the result.

```java
@KeycloakIntegrationTest
class SamlBrowserLoginIT {
    @InjectUser(config = LoginUser.class)
    ManagedUser user;

    @InjectSamlClient
    SamlClient saml;

    @Test
    void browserLoginReturnsAValidatedAssertion() {
        var flow = saml.startLogin();
        flow.login(user.getUsername(), user.getPassword());
        SamlLoginResult result = flow.awaitResult(30, TimeUnit.SECONDS);
        assertEquals(user.getUsername(), result.nameId());
        assertNotNull(result.sessionIndex());
    }
}
```

`@InjectSamlClient` logs in with the test's Playwright session by default; `browser = BrowserEngine.SELENIUM` selects the Framework's Selenium browser (see [Playwright testing](playwright-testing.md)). Use `startLogin()` and `flow.awaitResult(timeout, unit)` when a test needs to inspect or control the login page, exercise required actions, or drive additional browser steps. `doLogin(username, password)` is the short path for the normal username/password flow. The validated result also exposes `attributes()` so tests can assert configured SAML claims.

For custom authenticators, OTP/WebAuthn, consent, required actions, or custom login themes, use the interactive API and drive the screens through `flow.browser()` before inspecting the protocol result.
Registration and password reset are browser journeys that begin from Keycloak's login UI; follow the configured links and pages rather than assuming identical markup across themes.
For reset links delivered by email, configure the Framework test email server and inspect the message there.
Configure realm flows, required actions, users, and custom SPI through managed resources or the Keycloak Admin API.

Direct Grant is a separate OAuth request, not a browser journey.
The Framework's `doPasswordGrantRequest(username, password)` exercises the realm's Direct Grant flow; it cannot test browser authenticators, registration, password reset, themes, or user interaction.
Use browser login for those requirements.

For example, when the configured client requires consent, the test can assert and accept the intermediate consent screen before checking the final protocol result:

```java
var flow = saml.startLogin();
flow.login(user.getUsername(), user.getPassword());

var browser = flow.browser();
browser.waitForVisible("#kc-login", BrowserSession.DEFAULT_TIMEOUT);
assertTrue(browser.visibleText().contains("Profile"));
browser.click("#kc-login");   // "Yes"

SamlLoginResult result = flow.awaitResult(30, TimeUnit.SECONDS);
```

For a custom authenticator or required action, use CSS selectors on `flow.browser()` (`fill`, `click`, `value`, `waitForVisible`, `visibleText`). `KeycloakLogin` covers Keycloak's own forms (`submit`, `password`, `social`, `updateProfile`). When a test needs the engine's own API, call `unwrap(Page.class)`, or use the Framework's page objects with `browser = BrowserEngine.SELENIUM` and `flow.browser().unwrap(ManagedWebDriver.class)`. The flow helper does not assume a fixed sequence of screens; the test drives each expected step and waits for the final protocol response. OIDC tests start with `oidc.startLogin()` and finish with `awaitAuthorizationResponse()`; token exchange remains on the injected `OidcClient`.

The default SAML client requires Keycloak to sign its response and assertion and uses the realm's published signing certificate for validation. Provide a custom `ClientConfig` through `@InjectSamlClient(config = ...)` for client-specific settings.

### Existing SAML clients from realm JSON

A realm imported from JSON usually already contains its SAML clients, with their own entity IDs, ACS URLs, signing settings, NameID formats, and mappers.
Set `@InjectSamlClient(clientId = ...)` to the client's entity ID to log in through that client instead of creating a temporary one.
While the injected value is open, the extension adds its local ACS URL to the client's redirect URIs and sets it as the client's POST assertion consumer URL (`saml_assertion_consumer_url_post`) through the Admin API.
It restores both values when the value is closed, which happens at the end of its lifecycle or when the test calls `close()`.
It changes no other setting, so the response reflects the realm's own signing, NameID, and mapper configuration.
`config` cannot be combined with `clientId`; change an existing client through the realm JSON or the Admin API.

```java
@KeycloakIntegrationTest
class ExampleSpLoginIT {
    @InjectRealm(fromJson = "/example-realm.json")
    ManagedRealm realm;

    @InjectSamlClient(clientId = "https://sp.example.test/saml/metadata")
    SamlClient sp;

    @Test
    void spInitiatedLoginUsesTheRealmClient() {
        SamlLoginResult result = sp.doLogin("alice", "alice-password");
        assertEquals("alice@example.test", result.nameId());
        assertEquals(List.of("Alice"), result.attributes().get("givenName"));
    }
}
```

### IdP-initiated login

`startIdpInitiatedLogin()` opens `/realms/{realm}/protocol/saml/clients/{idpInitiatedSsoUrlName}`, using the client's `saml_idp_initiated_sso_url_name` attribute ("IdP-Initiated SSO URL name" in the admin console).
After the test drives the login pages, `awaitResult(...)` receives the unsolicited response at the local ACS and validates it like an SP-initiated response, except that there is no `InResponseTo` to match.
`result.relayState()` returns the RelayState Keycloak sent: the value passed to `startIdpInitiatedLogin(relayState)`, otherwise the client's `saml_idp_initiated_sso_relay_state`, or `null` when there is none.
`doIdpInitiatedLogin(username, password)` is the short path for the username/password form.
IdP-initiated login works for existing clients and for temporary clients whose `ClientConfig` sets `saml_idp_initiated_sso_url_name`.

```java
var flow = sp.startIdpInitiatedLogin();
flow.login("alice", "alice-password");
SamlLoginResult result = flow.awaitResult(30, TimeUnit.SECONDS);
assertEquals("/dashboard", result.relayState());
```

A second login in the same browser reuses Keycloak's SSO session and skips the login form.
To show the form again, end the user's sessions first, for example with `realm.admin().users().get(userId).logout()`.
See `SamlExistingClientIT` in the integration-test modules for both flows against a client imported from realm JSON.

### SAML limitations

The test SP does not sign AuthnRequests.
SP-initiated login therefore fails for a client that requires client signatures (`saml.client.signature`); use IdP-initiated login for such a client, since it sends no request.
Every response must be signed at the response level, the assertion level, or both; the signature is validated against the realm's published signing certificate.
SAML logout and encrypted assertions are outside the scope of this API.

This helper validates the assertion before returning identity data, but it does not implement an application's session, authorization policy, or full production SP behavior. For application acceptance tests, run the application/SP stack and assert its own authenticated session and authorization decisions.

For broker tests where Keycloak redirects to an external OIDC or SAML IdP, see the [broker authentication test guide](broker-testing-design.md). It covers deterministic IdP fixtures, first/post broker flows, mappers, and federated identity link assertions.

Device Authorization Grant and CIBA are non-browser journeys that can be added as protocol-specific APIs later. Account-console initiated actions and logout are adjacent journeys; test them explicitly when they are part of the realm requirements. They do not change the shared browser-flow contract.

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
