# Getting started

## Choose how Keycloak runs

The extensions do not depend on a server adapter. Pick one of two setups.

**Current Keycloak (the version your Keycloak Test Framework release targets, 26.8.x at this release).** Use the Framework's own embedded server: it runs inside the test JVM (`kc.test.server=embedded`; without that setting the Framework starts its distribution server in a child process), so no adapter, no runtime Maven plugin and no `KEYCLOAK_JAVA_HOME` are needed. Add the Framework and whichever extensions you want (`keycloak-test-framework-playwright`, `-mail`, `-saml`, `-broker`, `-auth-oidc`, `-ldap`, `-proxy`, `-visual`, ...) and run your tests. The `framework-integration-tests` module of this repository does exactly this; its tests cover Playwright and OIDC login, TOTP, SSO and logout, WebAuthn passkeys (including passkey-only sign-in), accessibility, SAML and OIDC brokering, and mail flows.

**Older Keycloak (15.0.2 and 19–26).** Add exactly one adapter (below). It starts Keycloak in a child JVM from Maven-resolved libraries. It is opt-in: without it, nothing in this project targets an older server. It also brings `keycloak-test-framework-admin-compat`, which lets the Framework's admin client talk to those older servers ([details](admin-client-compat.md)).

Snapshots (`@ResetKeycloakState`, `@InjectSnapshot`) and `ProviderFiles` work on the embedded server too ([snapshot](snapshot.md), [custom SPIs](custom-spi-testing.md)). Without an adapter, `ProviderFiles` turns a theme directory into the theme folder option and a Maven-built JAR or classes directory into a `dependency(groupId, artifactId)` of the test module, which must therefore be a test dependency; files outside a Maven module's `target` directory, and EARs, need an adapter.

The notes below are about the adapter setup; both setups use the POMs under [Configure Maven](#configure-maven).

Choose a supported Keycloak release to match the deployment you want to validate, then use its matching runtime artifact. The server starts in a child JVM from Maven-resolved libraries, so there is no ZIP installation or container to manage.
Keep integration tests in a separate Maven module so their dependencies do not conflict with application code or existing unit tests.
The adapter POM targets Keycloak 24.0.5.

## Supported versions

The releases, their server JDKs and artifacts are listed in [the setup reference](../skills/keycloak-test-framework-extensions/references/setup.md#supported-versions).

The Undertow adapter targets Keycloak 15.0.2; the Quarkus adapter targets Keycloak 19–26. Maven and the tests run on JDK 17 or later (the extensions are compiled for Java 17; this repository is built and tested with JDK 25). The server starts in a child JVM selected by the adapter's Java-home setting, on one of the JDKs listed for its Keycloak release, whatever JDK the tests run on (Keycloak has marked Java 17 deprecated since release 25). The embedded server runs in the test JVM, so there the tests' JDK is the server's.

## Configure Maven

Copy one of the complete POMs into a module of its own. CI builds and runs both, together with [a small mail test](../skills/keycloak-test-framework-extensions/assets/UpdatePasswordMailIT.java) that you can copy to check the setup.

- [pom-embedded.xml](../skills/keycloak-test-framework-extensions/assets/pom-embedded.xml) for current Keycloak on the Framework's embedded server.
- [pom-adapter.xml](../skills/keycloak-test-framework-extensions/assets/pom-adapter.xml) for an older release through a runtime adapter.

Each POM adds the project's Maven repository and imports `keycloak-test-framework-extensions-bom`, which also imports the matching Keycloak Test Framework BOM, so extension modules and Framework APIs stay aligned.
Replace `SET_A_RELEASE` in `keycloak-test-framework-extensions.version` with a release from the [releases page](https://github.com/wadahiro/keycloak-test-framework-extensions/releases); Maven does not resolve a version range in an imported BOM.

In the adapter POM, the runtime artifact under the runtime Maven plugin selects the Keycloak release. The plugin resolves the server's libraries in its own class realm, which keeps them off the test and IDE classpaths; see [runtime plugin setup](runtime-plugin.md).

Then add the extensions your tests use, each as a test dependency `io.github.wadahiro.keycloak.testframework:keycloak-test-framework-<name>`:

| `<name>` | For | Guide |
| --- | --- | --- |
| `auth-oidc`, `saml` | OIDC and SAML browser login | [login examples](client-login-examples.md) |
| `playwright`, `visual` | Browser tests with Playwright, theme screenshots | [Playwright](playwright-testing.md), [visual tests](visual-testing.md) |
| `broker` | External identity providers | [broker tests](broker-testing-design.md) |
| `ldap` | LDAP User Federation and mappers | [LDAP](ldap-testing.md) |
| `mail` | Password reset and other mail flows | [mail](../skills/keycloak-test-framework-extensions/references/mail.md) |
| `proxy` | Headers and client address from a reverse proxy | [reverse proxy](front-proxy-testing.md) |
| `diagnostics` | Evidence from failed tests | [diagnostics](diagnostics.md) |

The Framework's own OAuth module (`org.keycloak.testframework:keycloak-test-framework-oauth`) provides `@InjectOAuthClient`; `auth-oidc` provides `@InjectOidcClient`, which shares the browser journey API and logs in with Playwright without a Selenium browser.
Keep integration tests in a separate Maven module from applications or SPI providers compiled against older Keycloak APIs: Framework dependencies are on its test classpath and can conflict with old Keycloak types.

## Run a test

The Keycloak Test Framework reads `keycloak-test.properties` from the test classpath as an optional project-level defaults file. This is a Framework convention, not a file introduced by this extension. You can use environment variables or system properties instead; environment variables are convenient for CI matrices.

No `keycloak-test.properties` is needed to select the server or admin client; the adapter supplies those defaults.
You may create `src/test/resources/keycloak-test.properties` for optional Framework settings, such as using a headless browser in CI:

```properties
kc.test.browser=chrome-headless
```

For Keycloak 15.0.2, add the Undertow adapter and matching runtime artifact; set `KEYCLOAK_JAVA_HOME` to JDK 11, or set `kc.test.server.extension.undertow.java.home`.
For Keycloak 24.0.5, point `KEYCLOAK_JAVA_HOME` to JDK 17, then run the integration-test module with `mvn verify`.
Use the JDK listed in [the setup reference](../skills/keycloak-test-framework-extensions/references/setup.md#supported-versions) for other Keycloak versions, and make sure the runtime artifact configured in Maven matches the selected server version.
Each adapter contains default Framework supplier selections, so no `kc.test.server` or `kc.test.Keycloak` setting is needed in normal use.
Override those standard Framework settings only when you intentionally want another supplier.
The runtime artifact configured in Maven selects the Keycloak server version, so no separate version property is needed.

For test fixture setup and state snapshot behavior, see [snapshot lifecycle](snapshot.md).
