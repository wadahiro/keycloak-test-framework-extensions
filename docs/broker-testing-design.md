# Broker authentication testing

The `extension-broker` module provides OIDC and SAML test IdPs and a broker-link query API.
The integration tests exercise browser-mediated login through both protocols.

This extension targets Keycloak administrators and SPI developers who need deterministic tests for identity brokering. It is a Keycloak test helper, not a production OIDC/SAML provider implementation.

## Test topology

```mermaid
sequenceDiagram
    participant T as Test and browser
    participant K as Keycloak under test
    participant I as Local test IdP
    T->>K: Start app-facing OIDC or SAML login
    K->>T: Redirect browser to broker login
    T->>I: Follow redirect to external OIDC or SAML IdP
    I-->>T: Return deterministic IdP response
    T->>K: Continue broker callback and configured broker flows
    K-->>T: Return to app-facing OIDC callback or SAML ACS
    T->>K: Read user and federated identity link through Admin API
```

The IdP fixture runs in the test JVM and binds to a dynamic loopback port, so Keycloak must run on the same host. A containerized or remote Keycloak is not supported: the fixture has no setting for another address.

## Protocol roles

The test IdP is separate from the app-facing test client:

| Role | OIDC | SAML |
| --- | --- | --- |
| Start login to Keycloak under test | `OidcClient` (`startLogin()`) | Extension `SamlClient` |
| Simulate the external IdP | `OidcTestIdentityProvider` | `SamlTestIdentityProvider` |
| Complete and inspect the app-facing response | Framework OIDC token/user-info helpers | Extension's validated SAML ACS result |

The Framework `OAuthIdentityProvider` helper serves OIDC discovery metadata and JWKS, which is useful for token-verification tests but does not implement a complete interactive authorization-code broker flow. The extension's OIDC test IdP provides authorization, token, signing-key, and user-info endpoints for deterministic broker login.

## Test IdP API

The fixtures are separate per protocol, have class lifecycle by default, and take the next external identity explicitly before each login.
They generate and publish their own signing keys, so tests do not handcraft JWTs, XML, or signatures, and they complete the browser redirect without a login UI.
This keeps the test focused on Keycloak's broker configuration.
Use a second Keycloak when the external provider's own login UI or implementation must be tested.

The test, not the fixture, creates the identity provider, mappers and flows in the managed realm through the Admin API; the fixture only contributes endpoint and key settings.
The app-facing flow stays interactive, so both protocols share one browser surface for custom authenticators, consent pages, account-link confirmation and required actions.

Copy-ready examples, the API and the traps are in [the broker reference](../skills/keycloak-test-framework-extensions/references/broker.md).

## Scenarios covered

The OIDC integration test configures an IdP mapper, returns a known external claim, exercises the `VERIFY_PROFILE` required action, and asserts the mapped local user attribute and federated identity link.
The SAML integration test completes a first-broker-login profile review and asserts the federated identity link.
The OIDC post-login-flow test starts with an already-linked user, returns through the external IdP, drives an additional username/password authenticator, and validates the final OIDC response.
The browser-backed client helpers expose the browser while a flow is in progress, so tests can assert and interact with intermediate Keycloak pages.

## Broker-link query API

The Framework exposes `ManagedUser.admin().getFederatedIdentity()` for a known local user.
For users created during broker login, the extension adds a read-only helper, `BrokerIdentityLinks`, which only queries and normalizes Admin API data; assertions stay in JUnit or AssertJ.
See [the broker reference](../skills/keycloak-test-framework-extensions/references/broker.md#api).

## Scope and limitations

The test IdPs are intentionally small and deterministic.
They do not reproduce arbitrary third-party IdP UIs, logout, all OIDC extensions, SAML encryption, or every signature algorithm.
Use a separate Keycloak server when the test needs implementation-to-implementation interoperability rather than Keycloak configuration behavior.

## Custom authenticators and required actions

The extension does not define an authenticator SPI or assume a screen sequence.
Install the provider in the Keycloak runtime under test and drive its theme form from the flow's browser, as described in [the browser login reference](../skills/keycloak-test-framework-extensions/references/browser-login.md).
Built-in required actions such as profile update can be tested the same way, by adding the action to the user or through the review-profile step of the first broker login flow.
The test IdP runs outside Keycloak and simulates only the external identity provider, so no second Keycloak instance is started or tested.

## Version and dependency notes

The SPI/provider module and Framework integration-test module remain separate Maven modules. The integration module owns the current Framework test APIs and the test IdP fixtures; the SPI module compiles against its target Keycloak API. The test IdP fixtures must avoid linking to Keycloak server internals so that the process-managed server remains isolated from the test runner's provider implementation.
