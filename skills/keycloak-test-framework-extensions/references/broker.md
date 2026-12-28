# Testing identity brokering

`keycloak-test-framework-broker` runs a local external OIDC or SAML identity provider (IdP) in the test JVM.
Use it to test Keycloak's broker configuration: mappers, first and post broker login flows, and federated identity links.
The IdP has no login UI: it answers the redirect at once with the identity the test chose.

## Contents

- [Dependencies](#dependencies)
- [OIDC example](#oidc-example)
- [SAML differences](#saml-differences)
- [API](#api)
- [Post broker login and existing links](#post-broker-login-and-existing-links)
- [Traps](#traps)

## Dependencies

`keycloak-test-framework-broker`, test scope; the POMs in [setup](setup.md) include it, together with `auth-oidc` (`OidcClient`) and `saml` (`SamlClient`), which start the login.

## OIDC example

[OidcBrokerIT](../assets/OidcBrokerIT.java) is a complete test: an OIDC identity provider with a claim-to-attribute mapper, a first login that creates and links the user, and a denied login.
Its core is:

```java
var builder = IdentityProviderBuilder.create().alias("partner").providerId("oidc").enabled(true);
idp.keycloakConfig("broker-client", "broker-secret").forEach(builder::attribute);   // in @TestSetup
realm.admin().identityProviders().create(builder.build()).close();

idp.nextLogin(OidcIdentity.subject("directory-42").claim("preferred_username", "alice"));
var flow = app.startLogin();
KeycloakLogin.social(flow.browser(), "partner");
```

A mapper is an `org.keycloak.representations.idm.IdentityProviderMapperRepresentation` (`setName`, `setIdentityProviderAlias`, `setIdentityProviderMapper`, `setConfig`), added with `realm.admin().identityProviders().get("partner").addMapper(mapper)`.
An attribute it fills must be declared in the realm's user profile from Keycloak 24, or Keycloak drops it silently.
Drive further Keycloak screens (custom authenticator, consent, required action) through `flow.browser()`, see [browser login](browser-login.md).

## SAML differences

Inject `@InjectSamlTestIdentityProvider SamlTestIdentityProvider idp`, use `providerId("saml")` and `idp.keycloakConfig()` (no arguments), and set `.firstBrokerLoginFlowAlias("first broker login")`.
The application side is `@InjectSamlClient SamlClient app` (package `io.github.wadahiro.keycloak.testframework.saml`):

```java
idp.nextLogin(SamlIdentity.nameId("directory-84").attribute("email", "bob@example.test"));
var flow = app.startLogin();
KeycloakLogin.social(flow.browser(), "partner");
KeycloakLogin.updateProfile(flow.browser(), "Bob", "Example", "bob@example.test");
SamlLoginResult result = flow.awaitResult(30, TimeUnit.SECONDS);
var link = BrokerIdentityLinks.forRealm(realm).findByUsername("directory-84")
        .identityProvider("partner").orElseThrow();
```

Here the new user's username is the NameID.

## API

The OIDC IdP serves discovery, JWKS, authorization, token and user-info endpoints, returns `state` and `nonce`, issues single-use codes and checks the redirect URI and client secret at the token endpoint.
The SAML IdP serves metadata and an SSO endpoint for Redirect and POST requests, and returns a signed POST response with matching `InResponseTo`, destination, recipient, audience and `RelayState`.

Types are in `io.github.wadahiro.keycloak.testframework.broker`.
Both `@Inject...TestIdentityProvider` annotations take `lifecycle` (default `CLASS`) and `ref`.

| Type | Members |
| --- | --- |
| `OidcTestIdentityProvider` | `keycloakConfig(clientId, clientSecret)`, `nextLogin(OidcIdentity)`, `denyNextLogin()`, `getIssuer()`, `getAuthorizationUrl()`, `getTokenUrl()`, `getUserInfoUrl()`, `getJwksUrl()` |
| `OidcIdentity` | `subject(sub)`, `claim(name, value)` (ID token and user info) |
| `SamlTestIdentityProvider` | `keycloakConfig()`, `nextLogin(SamlIdentity)`, `denyNextLogin()`, `getEntityId()`, `getSsoUrl()`, `getMetadataUrl()`, `getSigningCertificate()` |
| `SamlIdentity` | `nameId(value)` (format `unspecified`), `attribute(name, value)`, `multiValueAttribute(name, values)`; the record constructor takes another format |
| `BrokerIdentityLinks` | `forRealm(realm)`, then `findByUsername(name)` or `findById(id)` |
| `BrokeredUser` | `id()`, `username()`, `identityLinks()`, `identityProvider(alias)` (`Optional`) |
| `BrokerIdentityLink` | `identityProvider()`, `externalUserId()`, `externalUsername()` |

## Post broker login and existing links

Set `.postBrokerLoginFlowAlias("my-flow")` on the builder after creating that flow with `realm.admin().flows()`.
To start from an already linked user, link it with the admin API (`org.keycloak.testframework.realm.FederatedIdentityBuilder`):

```java
user.admin().addFederatedIdentity("partner",
        FederatedIdentityBuilder.create("partner", "directory-42", "alice").build());
```

## Traps

- `nextLogin` and `denyNextLogin` apply to one authorization request. A later OIDC request without `nextLogin` returns the subject `external-user` with no claims.
- The OIDC IdP answers only client ids registered with `keycloakConfig`; others get HTTP 400.
- `denyNextLogin()` returns `access_denied` (OIDC) or an `AuthnFailed` status (SAML). After a denied OIDC login Keycloak stays on its own page: the application gets no redirect, so `redirected()` is false and `error()` is null.
- Setup done in `@TestSetup` stays for the whole class. `realm.cleanup()` actions run after every test method, so do not register the removal there.
- The SAML IdP signs the response only; its assertions carry no signature.
- A `VERIFY_PROFILE` required action may follow the profile review on some releases: if `flow.browser().currentUrl()` contains `execution=VERIFY_PROFILE`, submit it with `updateProfile` again.
- `KeycloakLogin.updateProfile` waits for the profile form; drop the call if your claims and flow skip that screen.
- The IdP listens on a `127.0.0.1` port, so Keycloak must run on the same host. A containerized or remote Keycloak is not supported.
- Logout, SAML encryption and other signature algorithms are not simulated. To test against a real provider, run a second Keycloak.
