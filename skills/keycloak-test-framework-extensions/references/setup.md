# Setup: POMs, versions, JDKs and packages

A test module needs this project's extensions on top of the Keycloak Test Framework.
Start from one of these complete POMs, and check it with [a small mail test](../assets/UpdatePasswordMailIT.java) put in `src/test/java/example/`.

| Server | POM | Run |
| --- | --- | --- |
| Current Keycloak (26.8.x), inside the test JVM | [pom-embedded.xml](../assets/pom-embedded.xml) | `mvn verify` |
| An older release, in a child JVM | [pom-adapter.xml](../assets/pom-adapter.xml) | `KEYCLOAK_JAVA_HOME=<server JDK> mvn verify` |

Maven and the tests need JDK 17 or later.
Releases are published on the `mvn-repo` branch, not on Maven Central, and are listed on the [releases page](https://github.com/wadahiro/keycloak-test-framework-extensions/releases).
The POMs leave the version as `SET_A_RELEASE`: write the latest release there, which this prints (or read it from the releases page). Maven does not resolve a version range such as `[0,)` in an imported BOM.
Write the version into the POM rather than passing it with `-D`: the Quarkus server process reads the POM again and does not see command-line properties.

```sh
curl -s https://raw.githubusercontent.com/wadahiro/keycloak-test-framework-extensions/mvn-repo/io/github/wadahiro/keycloak/testframework/keycloak-test-framework-extensions-bom/maven-metadata.xml | sed -n 's:.*<release>\(.*\)</release>.*:\1:p'
```

## Current Keycloak

The embedded server is selected with `kc.test.server=embedded`; without it the Framework starts its distribution server in a child process.
No adapter, runtime Maven plugin or `KEYCLOAK_JAVA_HOME` is needed, and the tests' JDK is the server's.

## Supported versions

| Keycloak | Server JDK | Adapter | Runtime artifact |
| --- | --- | --- | --- |
| 15.0.2 | 11 | `keycloak-test-framework-undertow` | `keycloak-test-runtime-undertow15` |
| 19.0.3, 20.0.5, 21.0.2, 21.1.2, 22.0.5, 23.0.7, 24.0.5 | 17 | `keycloak-test-framework-quarkus` | `keycloak-test-runtime-quarkus<major>` (`keycloak-test-runtime-quarkus21-0` for 21.0.2) |
| 25.0.6, 26.0.8, 26.4.7 | 21 (also 17) | `keycloak-test-framework-quarkus` | `keycloak-test-runtime-quarkus25`, `keycloak-test-runtime-quarkus26-0`, `keycloak-test-runtime-quarkus26-4` |
| 26.8.3 | 25 (also 17, 21) | `keycloak-test-framework-quarkus` | `keycloak-test-runtime-quarkus26` |

- The runtime artifact is a dependency of `keycloak-test-runtime-maven-plugin`, not of the project. Use one per module; it selects the Keycloak version. Plugin and runtime take the same version, which the BOM does not manage.
- The plugin's `prepare` goal writes `target/test-classes/META-INF/keycloak-test-runtime.properties`; bind it to `process-test-classes`.
- The server JDK comes from `KEYCLOAK_JAVA_HOME`, or from `kc.test.server.extension.quarkus.java.home` / `kc.test.server.extension.undertow.java.home`.
- The adapter selects the `server` and `keycloak` suppliers itself.

## Artifacts and packages

Artifacts are `keycloak-test-framework-<name>`, test scope; packages are under `io.github.wadahiro.keycloak.testframework`.

| `<name>` | Package | Main types |
| --- | --- | --- |
| `auth-oidc`, `saml` | `.auth`, `.saml` | `OidcClient`, `InteractiveAuthenticationFlow` (`.auth`); `SamlClient` |
| `browser` (comes with the two above) | `.browser` | `KeycloakLogin`, `BrowserSession`, `AuthorizationResponse`, `Totp` |
| `playwright` | `.playwright` | `ManagedPlaywright`, `KeycloakPages`, `VirtualAuthenticator` |
| `mail` | `.mail` | `MailInbox`, `Mail` |
| `broker` | `.broker` | `BrokerIdentityLinks` |
| `ldap`, `proxy` | `.ldap`, `.proxy` | `LdapTestServer`; `FrontProxy` |
| `snapshot`, `server-time` | `.snapshot`, `.time` | `Snapshot`, `ResetKeycloakState`; `ServerTime` |
| `visual`, `diagnostics` | `.visual`, `.diagnostics` | `Visual`; `KeycloakDiagnostics` |
| `provider-files` (the adapters bring it) | `.providers` | `ProviderFiles` |

Each `@Inject…` annotation is in the package of the type it injects.
Optional Framework settings go in `src/test/resources/keycloak-test.properties`, for example `kc.test.browser=chrome-headless` for tests that use the Framework's Selenium browser.
