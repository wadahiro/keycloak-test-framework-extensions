# Testing behind a reverse proxy

`keycloak-test-framework-proxy` runs a reverse proxy in the test JVM that forwards to the managed Keycloak server.
Use it when a provider or setting depends on a header a proxy adds, on the client address in `X-Forwarded-For`, on HTTPS termination, or on a forwarded client certificate.

## Contents

- [Dependency and server option](#dependency-and-server-option)
- [Example](#example)
- [API](#api)
- [HTTPS](#https)
- [Mutual TLS](#mutual-tls)
- [Browsers](#browsers)
- [Traps](#traps)

## Dependency and server option

The BOM in [setup](setup.md) manages the version. Its POMs do not include this artifact, so add it:

```xml
<dependency>
    <groupId>io.github.wadahiro.keycloak.testframework</groupId>
    <artifactId>keycloak-test-framework-proxy</artifactId>
    <scope>test</scope>
</dependency>
```

Keycloak trusts forwarded headers only when told to. Set `proxy-headers` in the server configuration:

The two config types are in `org.keycloak.testframework.server`.

```java
public class ProxiedServerConfig implements KeycloakServerConfig {
    @Override
    public KeycloakServerConfigBuilder configure(KeycloakServerConfigBuilder config) {
        return config.option("proxy-headers", "xforwarded");
    }
}
```

The adapters translate it for Keycloak 19–23 (`--proxy=edge`) and 15.0.2 (Undertow, `xforwarded` only).
Without it, Keycloak builds URLs from its own address and ignores the forwarded host, port and protocol.
To also deploy your provider, add it to the same builder, see [providers](providers.md).

## Example

```java
import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.proxy.FrontProxy;
import io.github.wadahiro.keycloak.testframework.proxy.InjectFrontProxy;

@KeycloakIntegrationTest(config = ProxiedServerConfig.class)
class ProxyLoginIT {
    @InjectUser(config = AliceUser.class)
    ManagedUser user;

    @InjectFrontProxy
    FrontProxy proxy;

    @InjectOidcClient
    OidcClient oauth;

    @Test
    void loginThroughTheProxy() {
        proxy.header("X-Client-Cert-Subject", "CN=alice,O=Example").clientAddress("10.0.0.15");
        oauth.baseUrl(proxy.getBaseUrl());

        var flow = oauth.startLogin();
        flow.login(user.getUsername(), user.getPassword());
        assertTrue(flow.awaitAuthorizationResponse().redirected());
    }

    public static class AliceUser implements UserConfig {
        @Override
        public UserBuilder configure(UserBuilder user) {
            return user.username("alice").password("alice-password").name("Alice", "Example")
                    .email("alice@example.test");
        }
    }
}
```

The other annotations and `ManagedUser`, `UserConfig` and `UserBuilder` are the Framework's (`org.keycloak.testframework.annotations`, `.realm`).

`oauth.baseUrl(...)` sends the login redirect, token and user-info requests through the proxy. Point any other HTTP client at the same URLs.

## API

| Annotation attribute | Default | Meaning |
| --- | --- | --- |
| `lifecycle`, `ref` | `CLASS`, `""` | Use `ref` for several proxies in one class |
| `tls` | `false` | Listen on HTTPS |
| `clientAuth` | `FrontProxy.ClientAuth.NONE` | `WANT` or `NEED` a client certificate; requires `tls` |
| `clientCertificateSubjectHeader` | `""` | Header for the certificate's subject DN (RFC 2253) |
| `clientCertificateHeader` | `""` | Header for the certificate as URL-encoded PEM (nginx's `$ssl_client_escaped_cert`) |

| `FrontProxy` | |
| --- | --- |
| `getBaseUrl()`, `getRealmUrl(realm)`, `getPort()`, `isTls()` | Where the proxy listens |
| `header(name, value)`, `removeHeader(name)` | Add or stop adding a request header; it replaces the client's |
| `stripHeader(name)` | Drop a header the client sends |
| `clientAddress(address)` | Value of `X-Forwarded-For`; `null` means the real client. In a comma-separated chain Keycloak reports the left-most entry |
| `reset()` | Clear the three settings above; runs before each test |
| `sslContext()`, `sslContext(certificate)`, `getCertificate()`, `getTrustStore()` | TLS only |

`X-Forwarded-For`, `-Host`, `-Port` and `-Proto` are always set by the proxy; `Forwarded` and `X-Forwarded-*` from the client are replaced.

## HTTPS

`@InjectFrontProxy(tls = true)` terminates TLS with a self-signed certificate for `127.0.0.1` and `localhost`, and forwards plain HTTP with `X-Forwarded-Proto: https`.
Java clients must trust it: `HttpClient.newBuilder().sslContext(proxy.sslContext()).build()`.
The `OidcClient` back channel has its own HTTP client, so replace it (`HttpClients` is `org.apache.http.impl.client.HttpClients`).
Closing it throws `IOException`, so declare the test method `throws Exception` (the keystore code under [Browsers](#browsers) needs that too):

```java
proxy.clientAddress("203.0.113.10");
oauth.baseUrl(proxy.getBaseUrl());
try (var backChannel = HttpClients.custom().setSSLContext(proxy.sslContext()).build()) {
    oauth.httpClient().set(backChannel);
    var flow = oauth.startLogin();
    flow.login(user.getUsername(), user.getPassword());
    assertTrue(oauth.doAccessTokenRequest(flow.awaitAuthorizationResponse().code()).isSuccess());
} finally {
    oauth.httpClient().reset();
}
```

## Mutual TLS

```java
@InjectFrontProxy(tls = true, clientAuth = FrontProxy.ClientAuth.WANT,
        clientCertificateSubjectHeader = "X-Client-Cert-Subject",
        clientCertificateHeader = "X-Client-Cert")
FrontProxy proxy;
```

`ClientCertificate.generate("CN=alice,O=Example")` creates a certificate and key; present it with `proxy.sslContext(certificate)`.
`WANT` also accepts clients without one; `NEED` fails their handshake. Any certificate is accepted.
`clientCertificateHeader` sends what nginx's `$ssl_client_escaped_cert` holds, which Keycloak's `nginx` X.509 client certificate lookup reads.
The two headers are removed from client requests and added only for a presented certificate. `proxy.header(...)` overrides them, which simulates a certificate.

## Browsers

| Browser | Trusting the proxy | Client certificate |
| --- | --- | --- |
| Playwright | Nothing to do | `pw.newContext(o -> o.setClientCertificates(...))`, below |
| Selenium `htmlunit` (Framework default) | `FrontProxyBrowser.trust(browser, proxy)` before the first request | `FrontProxyBrowser.presentClientCertificate(browser, proxy, certificate)` |
| Selenium `chrome-headless` | Nothing to do | Not possible; use `proxy.header(...)` |

Other Selenium browsers are not supported. `browser` is a `ManagedWebDriver`, and `FrontProxyBrowser` needs `org.keycloak.testframework:keycloak-test-framework-ui` on the test classpath.

For Playwright, `pw` is an `@InjectPlaywright ManagedPlaywright` field, and its contexts ignore HTTPS errors by default (`kctf.playwright.ignoreHttpsErrors`). `origin` is the proxy's scheme and authority, without a path:

```java
var pfx = new ByteArrayOutputStream();
certificate.getKeyStore().store(pfx, certificate.getPassword());
var clientCertificate = new com.microsoft.playwright.options.ClientCertificate(origin)
        .setPfx(pfx.toByteArray()).setPassphrase(new String(certificate.getPassword()));
try (var context = pw.newContext(o -> o.setClientCertificates(List.of(clientCertificate)))) {
    context.newPage().navigate(proxy.getRealmUrl(realm.getName()));
}
```

## Traps

- Over plain HTTP, a public client address makes a browser login stop at "HTTPS required". Use a private address (such as `10.0.0.15`), `tls = true`, or SSL requirement `none` on the test realm.
- `header()` rejects `Connection`, `Content-Length`, `Expect`, `Host` and `Upgrade`.
- Bodies and `Location` headers are not rewritten, and WebSocket upgrades are not proxied. It listens on `127.0.0.1` with HTTP/1.1.
- Keycloak 15.0.2 reports `X-Forwarded-For` verbatim even without `proxy-headers`; set the option to get the left-most address.
