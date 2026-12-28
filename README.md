# Keycloak Test Framework Extensions

Extensions for the [Keycloak Test Framework](https://github.com/keycloak/keycloak/tree/main/test-framework). Each one is an independent Maven artifact you add only if you need it, and all of them run on the Framework's own embedded server in the test JVM:

- browser testing with Playwright (login, SSO and logout, TOTP, passkeys, accessibility, video of failures)
- OIDC and SAML client login, and identity brokering
- mail flows such as password reset, LDAP federation, and a front proxy
- small conveniences, such as `ProviderFiles` for deploying build output (globs, theme directories, EARs) without extra Maven wiring
- visual regression tests for themes, and database or state snapshots
- diagnostics for failed tests: the server log, the mail and the realm state of the failing test, in a directory any CI can keep

## Testing older Keycloak versions (optional feature)

Keycloak Test Framework targets current Keycloak. If you also operate older releases, add one *runtime adapter* to test against them: Keycloak 15.0.2 (Undertow adapter) and selected releases 19 through 26 (Quarkus adapter). The adapter resolves the server from Maven and starts it in a child JVM; no Keycloak ZIP installation or container is needed. It also lets the Framework's admin client talk to older servers. Nothing else in this project depends on it; leave it out and the extensions above are unaffected. See [supported versions and JDKs](docs/getting-started.md#supported-versions).

## Getting started

Add the GitHub-hosted Maven repository to your integration-test module. Releases are published on the `mvn-repo` branch; they are not available from Maven Central.

```xml
<repositories>
    <repository>
        <id>keycloak-test-framework-extensions</id>
        <url>https://raw.githubusercontent.com/wadahiro/keycloak-test-framework-extensions/mvn-repo</url>
        <snapshots><enabled>false</enabled></snapshots>
    </repository>
</repositories>
```

Then follow the [Getting Started guide](docs/getting-started.md). The extensions work on the Framework's embedded server as they are; the older-version adapters are a separate, optional feature.

Further guides cover [OIDC and SAML browser login](docs/client-login-examples.md), [identity brokering](docs/broker-testing-design.md), [custom SPI testing](docs/custom-spi-testing.md), [LDAP federation](docs/ldap-testing.md), [mail flows such as password reset](docs/mail-testing.md), [browser tests with Playwright](docs/playwright-testing.md), [visual regression tests for themes](docs/visual-testing.md), [reverse-proxy headers and client addresses](docs/front-proxy-testing.md), [state reset](docs/snapshot.md), [server time and scheduled tasks](docs/server-time.md), [diagnosing failed tests](docs/diagnostics.md), [admin client on older Keycloak versions](docs/admin-client-compat.md), and [IDE test execution](docs/ide-testing.md).

## Agent skill

The repository ships an [Agent Skill](https://agentskills.io/) that teaches a coding agent to use these extensions. Add it to your project with the [skills CLI](https://github.com/vercel-labs/skills):

```sh
npx skills add wadahiro/keycloak-test-framework-extensions
# or pin the release you depend on
npx skills add 'wadahiro/keycloak-test-framework-extensions#vX.Y.Z'
```

The CLI installs the skill directory into your project for the agents you choose and records it in `skills-lock.json`.

Apache-2.0; see [LICENSE](LICENSE) and [NOTICE](NOTICE).
