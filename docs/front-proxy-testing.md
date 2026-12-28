# Testing behind a reverse proxy

Deployments often put a reverse proxy in front of Keycloak.
The proxy may terminate mutual TLS and forward the client certificate subject in a request header, and it reports the client address in `X-Forwarded-For`.
Custom authenticators and required actions then decide by such a header or by `ClientConnection#getRemoteAddr()`.

A browser driven by Selenium cannot add request headers, and the managed server is reached directly on the loopback address.
The front proxy closes that gap: it runs in the test JVM, forwards HTTP to the managed Keycloak server, and adds the headers the test configures.

The dependency, a complete test, the API and the traps are in [the proxy reference](../skills/keycloak-test-framework-extensions/references/proxy.md).

## Trust the forwarded headers

Keycloak uses forwarded headers only when it is configured to trust them, with the server option `proxy-headers=xforwarded`.
The server is shared by every test class with the same server configuration, so the option belongs to that configuration rather than to the proxy.

| Runtime | What the option does |
| --- | --- |
| Keycloak 24–26 (Quarkus) | Passed through as `--proxy-headers=xforwarded` |
| Keycloak 19–23 (Quarkus) | Translated to `--proxy=edge`, since these releases have no `proxy-headers`; an explicit `proxy` option takes precedence |
| Keycloak 15.0.2 (Undertow) | Enables Undertow's proxy address forwarding, the equivalent of WildFly's `proxy-address-forwarding="true"`; only `xforwarded` is accepted |

## Inject the proxy

The proxy sets `X-Forwarded-For`, `-Host`, `-Port` and `-Proto` itself, so Keycloak builds redirects, form actions, cookie paths and the token issuer for the proxy.
Extra headers and the client address apply per test.
It does not rewrite bodies or `Location` headers: Keycloak emits the proxy's URLs itself once it trusts the headers.
See [the example](../skills/keycloak-test-framework-extensions/references/proxy.md#example).

## Client address and SSL requirements

A realm's default SSL requirement, "external requests", treats loopback and private addresses as local.
Through a plain HTTP proxy, a public client address such as `203.0.113.10` makes Keycloak demand HTTPS, so a browser login from that address stops at "HTTPS required".
Use an HTTPS proxy (below) for browser flows from a public address; the integration tests complete such a login on Keycloak 15.0.2 and 26.
With plain HTTP, use a private address (`10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`) or set the test realm's SSL requirement to `none`.
Requests that do not check the SSL requirement, such as a custom realm resource, can use any address.

## HTTPS

`tls = true` makes the proxy behave like one that terminates TLS in front of Keycloak: it generates a self-signed certificate per proxy, and Keycloak builds `https://` URLs and sets secure cookies.
The default stays plain HTTP. Every client has to be told to trust the certificate, or ignore it; see [the reference](../skills/keycloak-test-framework-extensions/references/proxy.md#https).

## Mutual TLS

A proxy that terminates mutual TLS forwards the client certificate to Keycloak in request headers, which is what a custom authenticator reads.
The test proxy accepts any certificate, because the test decides which one to present, and removes the certificate headers from client requests so a client cannot forge them.
Not every browser can present a certificate, so a configured header can stand in for one; see [mutual TLS](../skills/keycloak-test-framework-extensions/references/proxy.md#mutual-tls) and [browsers](../skills/keycloak-test-framework-extensions/references/proxy.md#browsers).
In this repository, [`FrontProxyTlsIT`](../quarkus-integration-tests/src/test/java/io/github/wadahiro/keycloak/testframework/quarkus/FrontProxyTlsIT.java) presents a client certificate from a Playwright context.
`FrontProxyBrowser` configures `htmlunit` through HtmlUnit's public `WebClientOptions#setSSLContext`, without changing the Framework.

## Limitations

- The proxy speaks HTTP/1.1 on `127.0.0.1` and forwards to the server over HTTP; it does not proxy WebSocket upgrades.
- With TLS the certificate is self-signed and generated per proxy; clients must trust it explicitly ([how](../skills/keycloak-test-framework-extensions/references/proxy.md#https)).
  Client certificates are not validated against a CA, and revocation is not checked.
- Request and response bodies are buffered in memory.
- On Keycloak 15.0.2 the embedded runtime, like the Keycloak 15 testsuite server it is based on, reports `X-Forwarded-For` verbatim as the client address even without `proxy-headers`; set the option to get the left-most address, as WildFly reports it.
