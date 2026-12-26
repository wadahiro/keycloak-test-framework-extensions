# Extension API and consumer setup

Install the required modules locally until artifacts are published:

```sh
# Each runtime module belongs to a Maven profile, so select the profile of your Keycloak release with its module.
mvn -Pkeycloak26 -pl runtime-classpath-maven-plugin,extension-quarkus,extension-snapshot,extension-saml,extension-broker,extension-ldap,extension-mail,extension-proxy,extension-server-time,runtime-quarkus,runtime-quarkus/26 -am install -DskipTests
# Other releases replace keycloak26 and runtime-quarkus/26 with one of these pairs:
#   keycloak19   runtime-quarkus/19      keycloak20   runtime-quarkus/20      keycloak21-0 runtime-quarkus/21.0
#   keycloak21   runtime-quarkus/21      keycloak22   runtime-quarkus/22      keycloak23   runtime-quarkus/23
#   keycloak24   runtime-quarkus/24      keycloak25   runtime-quarkus/25      keycloak26-0 runtime-quarkus/26.0
#   keycloak26-4 runtime-quarkus/26.4
# For the Keycloak 15.0.2 adapter and integration tests:
mvn -Pundertow15 -pl undertow-integration-tests -am install -DskipTests
```

Import `io.github.wadahiro.keycloak.testframework:keycloak-test-framework-extensions-bom` in dependency management and omit versions on extension and Framework test dependencies.
Set `keycloak-test-framework-extensions.version` once; `[0,)` selects the latest published release, while a fixed version makes builds repeatable.
The extensions BOM imports the Keycloak Test Framework BOM used to build the extension.
Add `keycloak-test-framework-quarkus` to a separate integration-test module with test scope.
Configure one matching `keycloak-test-runtime-quarkus<major>` artifact as a dependency of `keycloak-test-runtime-maven-plugin`, not as a project dependency.
Use the same version property for the runtime Maven plugin and its runtime artifact, which are not version-managed by the BOM.
The runtime Maven plugin keeps server libraries outside the test and IDE classpaths.

The selected adapter automatically configures its `server` and `keycloak` suppliers.
The runtime Maven plugin's selected runtime artifact determines the exact Keycloak version, so a separate version property is not needed.
Set `KEYCLOAK_JAVA_HOME` to the server JDK, or use the extension-specific Java-home setting if the environment variable is not suitable.

For optional Framework defaults such as headless browser selection, `src/test/resources/keycloak-test.properties` may contain:

```properties
kc.test.browser=chrome-headless
```

Set `KEYCLOAK_JAVA_HOME` to the server JDK: 17 for Keycloak 20–24, 21 for 25, or 25 for 26.
The Test Framework and IDE JUnit process use JDK 17 or later.
The child Keycloak process uses `KEYCLOAK_JAVA_HOME` independently.

## Deploy a custom SPI

Declare providers through the official Framework server configuration.
Both the Quarkus and Undertow 15 adapters consume `dependency(...)` and `dependencyCurrentProject()`; each adapter makes the provider visible through its own runtime loading mechanism.

When provider sources are in the integration-test module's main source set, use:

```java
public final class ServerConfig implements KeycloakServerConfig {
    @Override
    public KeycloakServerConfigBuilder configure(KeycloakServerConfigBuilder config) {
        return config.dependencyCurrentProject();
    }
}
```

Then select it on the test class with `@KeycloakIntegrationTest(config = ServerConfig.class)`.
The Quarkus adapter packages the compiled module as a provider JAR.
The Undertow 15 adapter deploys the compiled classes directory in its isolated server JVM like a provider JAR.

For a separately built SPI artifact, declare it in the server configuration with `config.dependency("groupId", "artifactId")` and make sure that artifact is resolvable from the Maven repository.
Keep SPI development and Framework integration tests in separate Maven modules when they target different Keycloak API versions.

To deploy archives from disk instead of resolved Maven artifacts, for example a provider JAR built by another module or a Keycloak 15 EAR, use `ProviderFiles.add(config, "../example-ear/target/example-ear-*.ear")` from `io.github.wadahiro.keycloak.testframework.providers`.
It accepts JAR files and exploded directories on both adapters, and EAR archives on Undertow 15 only (Quarkus rejects them; pass the JARs instead).
The last path segment may be a glob that must match exactly one file; missing files, globs matching none or several, and unsupported types fail clearly.
Provider files deploy after every `dependency(...)` artifact, in the order added; the Framework keeps `dependency(...)` artifacts in an unordered set.

The Quarkus adapter places registered provider JARs in its isolated server home before bootstrap.
The Undertow 15 adapter keeps provider JARs off the child JVM classpath and deploys them before Keycloak boots, as WildFly deploys a provider JAR present at startup.
Classes are found parent first (Keycloak before the provider), while Keycloak registrations (`META-INF/services/org.keycloak.*`), `META-INF/keycloak-themes.json`, `theme/` and `theme-resources/` are read from the provider only.
A provider factory with the same SPI and provider id as a built-in one replaces it, and the child `server.log` records each replacement as a `KCTF_PROVIDER OVERRIDE spi=... id=... provider=... replaces=...` line.
Themes, theme resources and SPI definitions (`org.keycloak.provider.Spi`) in provider JARs are deployed with them; see `docs/custom-spi-testing.md`.
Provider changes require a fresh server process.
`spiOption` works on every Quarkus release. Choose a default provider with `option("spi-<spi>--provider", id)`; before Keycloak 26.3 the adapter rewrites the `--` separators to `-`.

To move Keycloak's clock or run a scheduled task now, inject `@InjectServerTime ServerTime` (`set(Duration)`, `reset()`, `runScheduledTask(name)`) instead of deploying a provider for it; see `docs/server-time.md`. Providers that read the system clock (`ZonedDateTime.now()`, `new Date()`, ...) follow it too, without any test change; `-Dkctf.provider-clock=false` turns that off.

The Undertow 15 adapter consumes provider dependencies, provider files and `spiOption(spi, provider, key, value)` from `KeycloakServerConfigBuilder`; it writes each SPI option into the Keycloak 15 JSON configuration as `<spi>.<provider>.<key>` and rejects other server options or feature flags, which its fixed Keycloak 15 bootstrap cannot apply.
The one exception is `proxy-headers=xforwarded`, which enables Undertow's proxy address forwarding (see below).
Run its integration tests with `mvn -Pundertow15 verify`, the Test Framework on JDK 17 or later, and `KEYCLOAK_JAVA_HOME` set to JDK 11.

The runtime Maven plugin generates `target/test-classes/META-INF/keycloak-test-runtime.properties`; bind `prepare` to `process-test-classes` or run it before direct IDE JUnit launches.
See the [runtime plugin guide](../../../docs/runtime-plugin.md), [snapshot guide](../../../docs/snapshot.md), and [IDE guide](../../../docs/ide-testing.md).

For LDAP federation tests, add `keycloak-test-framework-ldap` with test scope.
It starts an UnboundID in-memory LDAP server and restores its directory snapshot alongside the database baseline.
`@InjectLdapTestServer(schema = "ldap/x-example.schema")` merges custom attribute types and object classes from classpath (or `file:`) schema files into the standard schema; `.ldif` files hold subschema or OpenLDAP `cn=config` entries, `.schema` files use OpenLDAP `slapd.conf` syntax.
`memberOf = true` maintains a read-only operational `memberOf` on member entries from groups' `member` values (`memberOfMembershipAttributes` selects others, such as `uniqueMember`), for `group-ldap-mapper` with `GET_GROUPS_FROM_USER_MEMBEROF_ATTRIBUTE` and `(memberOf=...)` filters.
Writes through `ldap.directory()` bypass the emulation until the next LDAP client read, snapshot capture, or `ldap.synchronizeMemberOf()`.
Both options are off by default.
See the [LDAP testing guide](../../../docs/ldap-testing.md).

## Mail

For flows that send mail, add `keycloak-test-framework-mail` with test scope and inject `@InjectMailInbox MailInbox`.
`awaitMail()` returns a `Mail` with `subject()`, `to()`, `text()`, `html()`, and `link("fragment")`.
The Framework's in-memory SMTP server is used and the realm is pointed at it automatically; the inbox joins the snapshot lifecycle.
See the [mail testing guide](../../../docs/mail-testing.md).

## Playwright

Artifact `keycloak-test-framework-playwright`, package `io.github.wadahiro.keycloak.testframework.playwright`.

- `@InjectPlaywright ManagedPlaywright pw` (lifecycle METHOD by default; CLASS allowed; GLOBAL rejected). `pw.page()`, `pw.newPage()`, `pw.context()`, `pw.newContext()`, `pw.session()`, `pw.reset()`, `pw.baseUrl()`, `pw.outputDirectory()` return plain Playwright objects.
- `AuthorizationResponse.await(PlaywrightBrowserSession.of(page), redirectUri)` / `.parse(url)` (package `...browser`) replaces `oauth.parseLoginResponse()`; `KeycloakPages.login(page, user, password)`.
- `KeycloakLogin.otp/otpFromText/configureOtp` and `Totp` (artifact `...browser`) answer OTP prompts and the Configure OTP required action; `VirtualAuthenticator.attach(page)` (Chromium) is a software passkey; `Accessibility.assertNoViolations(page)` runs axe-core (optional dependency `com.deque.html.axe-core:playwright`); `kctf.playwright.video=on|retain-on-failure` records videos.
- `pw.session()` gives the session as a `BrowserSession`; `client.using(pw.session()).startLogin()` then `flow.login(user, password)` runs a login (for `OidcClient` and `SamlClient`).
- `BrowserSession` (artifact `keycloak-test-framework-browser`, engine-neutral: `navigate`, `currentUrl`, `waitForUrl`, `fill`, `click`, `title`, `text`, `visibleText`, `isVisible`, `waitForVisible`, `clearCookies`, `screenshot`, `unwrap`) with `SeleniumBrowserSession.of(managedWebDriver)` and `PlaywrightBrowserSession.of(managedPlaywright)`; `InteractiveAuthenticationFlow.browser()` returns it, so `OidcAuthentication` and the SAML flow run on either engine; `samlClient.using(session)` binds an injected SAML client to another session; `@InjectSamlClient` and `@InjectOidcClient` log in with the test's Playwright session by default (`browser = BrowserEngine.PLAYWRIGHT|SELENIUM|NONE`, `playwrightRef`) and start no Selenium browser unless `SELENIUM`; `@InjectOidcClient` (artifact `keycloak-test-framework-auth-oidc`) injects an `OidcClient`, the Framework's `OAuthClient` without the driver, with `app.using(session).startLogin()`. Call `flow.browser().unwrap(ManagedWebDriver.class)` for Selenium page objects.
- Settings `kctf.playwright.*` (browser, headless, timeout, trace, screenshot, output.dir, ...). Failed tests write `trace.zip` and `page-<n>.png` under `target/playwright/<Class>/<method>/`.

## Visual regression

Artifact `keycloak-test-framework-visual` (builds on the Playwright module), package `io.github.wadahiro.keycloak.testframework.visual`.

- `@InjectVisual Visual visual`; `visual.assertMatches(name, page[, VisualOptions])`, `assertMatches(name, locator)`, `assertMatches(name, BufferedImage)`, `compare(...)` returning `VisualResult`, `assertNoUnresolvedMessageKeys(page, allowed...)`.
- `VisualOptions` (immutable): `mask`, `pixelTolerance`, `maxDifferentPercent`, `viewport`, `viewportOnly`, `style`, `darkColorScheme`, `comparer`.
- Baselines: `src/test/resources/visual/keycloak-<major>/<name>.png`; update with `-Dkctf.visual.update=missing|true` on the reference environment only; `kctf.visual.environment` names the reference environment and `kctf.visual.environment.mismatch=auto|skip|fail|compare` decides what a run in another environment does (`auto`: fail on CI, skip locally); updating in another environment needs `kctf.visual.update.force=true`. Failures write expected, actual and diff images and `target/visual/report.html`.

## SAML client login

For SAML browser login, add `keycloak-test-framework-saml` with test scope and inject `@InjectSamlClient SamlClient`.
Without `clientId`, it creates a temporary SAML client from `config`.
When the realm already defines the SAML client, for example from `@InjectRealm(fromJson = "/example-realm.json")`, set `clientId` to its entity ID instead, such as `@InjectSamlClient(clientId = "https://sp.example.test/saml/metadata")`.
The extension then adds its local ACS URL to that client's redirect URIs and POST assertion consumer URL through the Admin API, restores both when the value closes, and leaves signing, NameID, and mapper settings as the realm defines them.
Prefer this over recreating the client in test code when the goal is to verify the realm's real client configuration.

`startLogin()` runs SP-initiated login.
`startIdpInitiatedLogin()` opens the client's IdP-initiated SSO URL (`saml_idp_initiated_sso_url_name`) and accepts the unsolicited response; `result.relayState()` exposes the RelayState Keycloak sent.
Both return a flow whose `browser()` drives the login pages and whose `awaitResult(...)` validates the signed response.
End the user's sessions between logins in the same browser, or Keycloak's SSO session skips the login form.
The test SP does not sign AuthnRequests, so use IdP-initiated login for clients that require client signatures; encrypted assertions and logout are not supported.
See [browser login examples](../../../docs/client-login-examples.md#saml).

## Reverse-proxy headers and client address

When a provider decides by a header that a reverse proxy sets (for example a forwarded client certificate subject) or by the client address from `X-Forwarded-For`, add `keycloak-test-framework-proxy` with test scope and inject `@InjectFrontProxy FrontProxy`.
The proxy runs in the test JVM and forwards to the managed server; point browsers and HTTP clients at `proxy.getBaseUrl()` (for the Framework OAuth client: `oauth.baseUrl(proxy.getBaseUrl())`).
`proxy.header(name, value)` and `proxy.clientAddress(address)` apply to the following requests of the current test and are reset before each test.
Set `option("proxy-headers", "xforwarded")` in the server configuration so Keycloak trusts the forwarded headers: Keycloak 24–26 receive it as written, the Quarkus adapter translates it to `proxy=edge` for 20–23, and the Undertow 15 adapter enables Undertow proxy address forwarding.
Over plain HTTP, use a private client address for browser logins, because the default realm SSL requirement demands HTTPS from public addresses.
`@InjectFrontProxy(tls = true)` terminates HTTPS with a per-proxy self-signed certificate and forwards `X-Forwarded-Proto: https`, so public addresses work.
Trust it with `proxy.sslContext()` for HTTP clients, replace the Framework OAuth client's back-channel client with `oauth.httpClient().set(HttpClients.custom().setSSLContext(proxy.sslContext()).build())`, and call `FrontProxyBrowser.trust(browser, proxy)` for the `htmlunit` browser (`chrome-headless` already ignores certificate errors; headed Chrome and Firefox are unsupported).
For mutual TLS set `clientAuth = WANT` or `NEED` and `clientCertificateSubjectHeader`/`clientCertificateHeader`; present a `ClientCertificate.generate(subject)` with `proxy.sslContext(certificate)` or, in `htmlunit`, `FrontProxyBrowser.presentClientCertificate(...)`, and simulate it for `chrome-headless` with `proxy.header(...)`.
See the [reverse-proxy testing guide](../../../docs/front-proxy-testing.md).
