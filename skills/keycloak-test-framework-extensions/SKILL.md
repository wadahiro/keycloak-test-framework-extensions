---
name: keycloak-test-framework-extensions
description: Tests Keycloak with the io.github.wadahiro.keycloak.testframework extensions of the Keycloak Test Framework. Use when a project writes or debugs Keycloak integration tests that need OIDC or SAML browser login (Playwright or Selenium, custom themes and authenticators, OTP, passkeys), identity brokering, LDAP, mail, reverse-proxy headers, custom providers (SPI), server time, state reset, visual regression, failure diagnostics, or an older Keycloak release. Not for tests inside the Keycloak source tree.
license: Apache-2.0
compatibility: Maven project; tests run on JDK 17 or later, older Keycloak releases in their own server JDK
---

# Keycloak Test Framework extensions

Use this skill to add the extensions to a Maven project and to write or debug tests with them.
It is not a general Keycloak deployment or upgrade workflow.

Inspect the project's POMs and test configuration first, then pick how the server runs:

- **Current Keycloak (26.8.x):** the Framework's embedded server, inside the test JVM (`kc.test.server=embedded`). No adapter.
- **Another release (15.0.2, or 19–26):** one runtime adapter, which starts the server in a child JVM. Do not describe this as same-JVM embedded execution.

## Read only what the task needs

| Task | Read |
| --- | --- |
| Add the extensions: supported versions, server JDK, packages | [setup](references/setup.md), [pom-embedded](assets/pom-embedded.xml), [pom-adapter](assets/pom-adapter.xml) |
| Log in with OIDC or SAML, custom themes and screens, OTP, passkeys, Playwright | [browser login](references/browser-login.md), [OidcLoginIT](assets/OidcLoginIT.java), [SamlLoginIT](assets/SamlLoginIT.java) |
| Read the mail Keycloak sends | [mail](references/mail.md), [UpdatePasswordMailIT](assets/UpdatePasswordMailIT.java) |
| Deploy a provider or theme, SPI options, move the clock, run a scheduled task | [providers](references/providers.md) |
| Identity brokering: test OIDC/SAML IdP, broker flows, mappers, identity links | [broker](references/broker.md), [OidcBrokerIT](assets/OidcBrokerIT.java) |
| LDAP federation, custom schema, `memberOf` | [LDAP](references/ldap.md) |
| Reverse proxy: forwarded headers, client address, HTTPS, mutual TLS | [proxy](references/proxy.md) |
| Theme screenshots and missing message keys | [visual](references/visual.md) |
| Keep evidence of failed tests | [diagnostics](references/diagnostics.md) |
| A test or the test server fails | [troubleshooting](references/troubleshooting.md) |
| Reset server state between tests | [snapshot](references/snapshot.md) |
| Mixed JDKs, existing Java 11 modules, CI | [JDK isolation](references/jdk-isolation.md) |
| Run tests from IntelliJ IDEA or Eclipse | [IDE testing](references/ide-testing.md) |

This skill describes the release it was installed from; after upgrading the extensions, install it again.

## Rules

- Keep integration tests in their own Maven module, preferably Failsafe `*IT` tests. Framework dependencies bring newer Keycloak classes onto its classpath, so do not compile legacy SPI sources or tests there.
- Keep the application's Java target and unit-test runtime. Do not add server dependencies to the test classpath, or the modern Framework and JUnit to a Java 11 unit-test module.
- Keep the server GLOBAL. With snapshots, use CLASS fixtures; do not write your own reset scripts.
- Use a disposable server and test realms, never an operational realm.
- The extensions implement server lifecycle and state restoration; do not reimplement them with XML patches or shell-managed servers.

## Verify

Run the existing unit tests with their original JDK and the integration tests with the selected server.
Check the server version (`adminClient.serverInfo().getInfo().getSystemInfo().getVersion()`); a runtime adapter also logs `Starting Keycloak <version> on JDK <feature>`. `--release 11` does not prove Java 11 execution.
Say whether a fresh server or only a recreated realm was used.
Report the Framework version, the JDKs, the configured database (`kc.test.database`) and what was not tested.
Do not infer compatibility with releases outside [the supported versions](references/setup.md).
