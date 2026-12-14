# Diagnosing failed tests

When a test fails in CI you usually have a stack trace and nothing else: the server log is long, the mail the test received is gone, and the realm has been reset for the next test. `keycloak-test-framework-diagnostics` keeps that evidence. For each failed test it writes a small directory with

| File | Content |
|---|---|
| `index.html` | A summary page that links to everything else. Links are relative, so it works wherever the directory is opened. |
| `failure.txt`, `summary.json` | The stack trace and a machine-readable summary. |
| `server.log` or `jvm.log` | The Keycloak log of this test only. A runtime adapter's child process writes `server.log`; Keycloak in the test JVM (the Framework's embedded server) is captured as `jvm.log`. |
| `mail/` | The messages the test's mail inbox had received (when the mail extension is used). |
| `ldap/` | An LDIF dump of each in-memory LDAP server the test uses (when the LDAP extension is used), `userPassword` masked. |
| `realm/<name>/` | The clients, users and groups the test is concerned with, read through the admin API (opt-in, see [Narrowing the realm dump](#narrowing-the-realm-dump)): `clients.json`, `groups.json` (with members), `users.json` (attributes, groups, realm roles, federated identities, sessions), `realm.json` (settings, custom roles and flows, identity providers, components such as LDAP federation), `events.json`, `client-session-stats.json` and `scope.txt`. |

The evidence is taken right after the test method, **before** `@AfterEach`, the Framework's cleanup and a snapshot restore, so it shows the state the test failed in. A passing test leaves nothing. The directory is `target/kctf-diagnostics` (relative to the project, so every CI can collect it), and the console gets a short report of each failure.

## Turn it on

```xml
<dependency>
    <groupId>io.github.wadahiro.keycloak.testframework</groupId>
    <artifactId>keycloak-test-framework-diagnostics</artifactId>
    <scope>test</scope>
</dependency>
```

Then either annotate a class

```java
@KeycloakIntegrationTest
@KeycloakDiagnostics
class LoginTest { ... }
```

or switch it on for every test with one system property, which is the easier way to cover a whole build (the extension is registered through the JUnit service loader):

```properties
# src/test/resources/junit-platform.properties
junit.jupiter.extensions.autodetection.enabled=true
```

(`-Djunit.jupiter.extensions.autodetection.enabled=true` on the Maven command line does the same.) The mail and LDAP contributions are added automatically when `keycloak-test-framework-mail` or `keycloak-test-framework-ldap` is on the class path together with the diagnostics module.

## Settings

They are read through the Framework's configuration, so system properties, environment variables and `keycloak-test.properties` all work.

| Key | Default | Meaning |
|---|---|---|
| `kctf.diagnostics` | `failed` | `failed`, `always` (also for passing tests) or `off` |
| `kctf.diagnostics.output.dir` | `target/kctf-diagnostics` | Where the bundles go. Keep it inside the project: GitLab and most other CIs can only collect paths under the checkout. |
| `kctf.diagnostics.realm` | `false` | Also dump the clients, users and groups the test is concerned with through the admin API. Off by default because it asks the server for a lot, and the server may be what is broken. |
| `kctf.diagnostics.realm.scope` | `related` | `all` dumps every client, user and group instead (up to 50 users). |
| `kctf.diagnostics.realm.users`, `.clients`, `.groups` | empty | Comma-separated usernames, client ids and group paths to always include. |
| `kctf.diagnostics.redact` | `true` | Mask bearer tokens, JWTs, `password`/`secret`/`token`/`code` values and secret fields of the realm dump. Set `false` to keep everything. |
| `kctf.diagnostics.log.maxBytes` | `2097152` | The most of a log kept; the end is kept. |
| `kctf.diagnostics.timeout` | `10000` | Milliseconds one source may take. A hung server cannot hang the build. |
| `kctf.diagnostics.console` | `true` | Print a short report to the console. |

Masking is a safety net for logs and dumps that are uploaded to a CI, not a guarantee. Read a bundle before you publish it outside your team.

## Narrowing the realm dump

A realm holds far more than a test touches, so the dump contains only what the test is concerned with. An entry is included when

- the test's realm configuration declares it, or the test injected it as a `ManagedClient` or `ManagedUser`;
- it is named in `@KeycloakDiagnostics(users = "alice", clients = "app", groups = "/staff")` (on the class or the method) or in the `kctf.diagnostics.realm.users|clients|groups` settings;
- a realm event during the test refers to it (this needs events to be enabled in the realm); or
- it exists although the realm configuration does not declare it, so something created it after the setup, such as a user who registered during the test. Keycloak's own clients and service-account users do not count.

Each entry carries `relatedBecause`, so you can see why it is there, and `scope.txt` says how many were left out. `realm.json` leaves out the built-in authentication flows, client scopes and roles: what remains is what the test changed or added. `kctf.diagnostics.realm.scope=all` dumps everything.

## Keeping the directory in CI

The bundle is plain files, so any CI works. Tell it to keep `target/kctf-diagnostics` (and, if you use the Playwright extension, `target/playwright`, which has the traces and screenshots of the same tests) when the job fails.

**GitHub Actions**

```yaml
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

**GitLab CI** (the syntax is GitLab's documented one; it has not been run against a GitLab instance in this repository)

```yaml
integration-tests:
  script:
    - mvn -B verify
  artifacts:
    when: always            # keep the files of a failed job; on_failure also works
    expire_in: 1 week
    paths:
      - "**/target/kctf-diagnostics/"
      - "**/target/playwright/"
    reports:
      junit: "**/target/failsafe-reports/TEST-*.xml"
```

Open `index.html` of a failed test from the job's artifact browser. In the job log the report of each failure is a collapsed section, written with the section markers GitLab CI and GitHub Actions each understand (selected by the `GITLAB_CI` and `GITHUB_ACTIONS` variables); any other CI gets plain delimited text.

A Gradle build sets `kctf.diagnostics.output.dir` to a directory under `build/`.

## Servers in a child process

The Quarkus and Undertow runtime adapters publish the path of the server's log file as the system property `kctf.server.log.file`. The diagnostics extension copies only the part written during the failed test. If a test fails before its method runs (a failing `@BeforeEach` or a setup error), only the log and a summary are written, because the test's resources may not exist.

## Add your own evidence

Implement `DiagnosticsSource` and list it in `META-INF/services/io.github.wadahiro.keycloak.testframework.diagnostics.DiagnosticsSource`:

```java
public final class AuditSource implements DiagnosticsSource {
    public String id() { return "audit"; }
    public void collect(DiagnosticsContext context, Object begun, DiagnosticsBundle bundle) {
        for (MyResource resource : context.instances(MyResource.class)) {
            bundle.text("audit/" + resource.name() + ".txt", resource.dump());
        }
    }
}
```

`context.instances(Type.class)` returns the live Framework resources of that type. `bundle.text` and `bundle.json` apply the masking. An exception from a source is recorded in the summary and never replaces the test's own failure. Override `begin` to remember where your data starts when you only want what changed during the test.

## Limits

- A failure in `@BeforeAll` or in a class-level setup has no test method to attach to and is not collected.
- Only Keycloak resources injected by the Framework (`ManagedRealm`, `MailInbox`, ...) are visible to the sources. A resource you create yourself needs a source of its own.
- Log lines of a Keycloak running in the test JVM are taken from the JVM's loggers, so lines logged by other threads shortly after the failure may land in the next test's part.
