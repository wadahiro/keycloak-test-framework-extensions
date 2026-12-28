# Evidence from failed tests

`keycloak-test-framework-diagnostics` writes a directory with the evidence of each failed test. Use it when a stack trace from CI is not enough: the server log is long, the mail is gone and the realm is reset for the next test.

Add it with group id `io.github.wadahiro.keycloak.testframework` and test scope (see [setup](setup.md)), then annotate a class:

```java
import io.github.wadahiro.keycloak.testframework.diagnostics.KeycloakDiagnostics;

@KeycloakIntegrationTest
@KeycloakDiagnostics
public class LoginIT { }
```

To cover every test instead, put this in `src/test/resources/junit-platform.properties` (or pass it with `-D`):

```properties
junit.jupiter.extensions.autodetection.enabled=true
```

Contents: [bundle](#what-a-bundle-holds), [settings](#settings), [CI](#keep-it-in-ci), [own evidence](#add-your-own-evidence), [limits](#limits).

## What a bundle holds

Bundles go to `target/kctf-diagnostics`. The evidence is taken right after the test method, before `@AfterEach`, cleanup and snapshot restore. A passing test leaves nothing.

| File | Content |
| --- | --- |
| `index.html` | Summary page linking to the rest |
| `failure.txt`, `summary.json` | Stack trace and machine-readable summary |
| `server.log` or `jvm.log` | The log of this test: `server.log` from a runtime adapter, `jvm.log` from the embedded server |
| `mail/` | Messages in the test's inbox, with the mail extension |
| `ldap/` | LDIF of each in-memory LDAP server, `userPassword` masked, with the LDAP extension |
| `realm/<name>/` | Only with `kctf.diagnostics.realm=true`: `clients.json`, `groups.json` (with members), `users.json` (attributes, groups, realm roles, federated identities, sessions), `realm.json` (settings, custom roles and flows, identity providers, components such as LDAP federation), `events.json`, `client-session-stats.json` and `scope.txt` |

## Settings

They are read through the Framework's configuration: system properties, environment variables or `keycloak-test.properties`.

| Key | Default | Meaning |
| --- | --- | --- |
| `kctf.diagnostics` | `failed` | `failed`, `always` (passing tests too) or `off` |
| `kctf.diagnostics.output.dir` | `target/kctf-diagnostics` | Keep it inside the project so CI can collect it; Gradle builds use a directory under `build/` |
| `kctf.diagnostics.realm` | `false` | Dump realm state through the admin API |
| `kctf.diagnostics.realm.scope` | `related` | `all` dumps every client, user and group (up to 50 users) |
| `kctf.diagnostics.realm.users`, `.clients`, `.groups` | empty | Comma-separated usernames, client ids and group paths to always include |
| `kctf.diagnostics.redact` | `true` | Mask bearer tokens, JWTs, `password`/`secret`/`token`/`code` values and secret fields of the dump |
| `kctf.diagnostics.log.maxBytes` | `2097152` | Most of a log kept (the end) |
| `kctf.diagnostics.timeout` | `10000` | Milliseconds one source may take |
| `kctf.diagnostics.console` | `true` | Print a short report to the console |

With scope `related`, the dump holds what the realm configuration declares, what the test injected (`ManagedClient`, `ManagedUser`), what `@KeycloakDiagnostics(users = "alice", clients = "app", groups = "/staff")` (class or method) or the settings name, what realm events refer to (events must be enabled), and what was created after setup. `scope.txt` says how much was left out.

Masking is a safety net, not a guarantee. Read a bundle before you publish it outside your team.

## Keep it in CI

```yaml
# GitHub Actions
- name: Keep the diagnostics of failed tests
  if: failure()
  uses: actions/upload-artifact@v4
  with:
    name: kctf-diagnostics
    path: |
      **/target/kctf-diagnostics/
      **/target/playwright/
    if-no-files-found: ignore
```

```yaml
# GitLab CI
integration-tests:
  script:
    - mvn -B verify
  artifacts:
    when: always
    expire_in: 1 week
    paths:
      - "**/target/kctf-diagnostics/"
      - "**/target/playwright/"
    reports:
      junit: "**/target/failsafe-reports/TEST-*.xml"
```

## Add your own evidence

Implement `DiagnosticsSource` and list the class in `META-INF/services/io.github.wadahiro.keycloak.testframework.diagnostics.DiagnosticsSource`.
Here `MyResource` stands for a Framework resource of your own:

```java
public final class AuditSource implements DiagnosticsSource {
    @Override
    public String id() { return "audit"; }

    @Override
    public void collect(DiagnosticsContext context, Object begun, DiagnosticsBundle bundle) {
        for (MyResource resource : context.instances(MyResource.class)) {
            bundle.text("audit/" + resource.name() + ".txt", resource.dump());
        }
    }
}
```

`context.instances(type)` returns the live Framework resources of a type. `bundle.text` and `bundle.json` apply the masking. An exception from a source is recorded in the summary and does not replace the test's failure. Override `begin` to remember where your data starts.

## Limits

- A failure in `@BeforeAll` or class-level setup is not collected.
- A test that fails before its method runs gets only the log and a summary.
- Sources see only resources injected by the Framework; a resource you create yourself needs its own source.
- With the embedded server, log lines of other threads shortly after a failure may land in the next test's part.
