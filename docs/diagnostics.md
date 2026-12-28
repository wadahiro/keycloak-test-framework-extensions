# Diagnosing failed tests

When a test fails in CI you usually have a stack trace and nothing else: the server log is long, the mail the test received is gone, and the realm has been reset for the next test. `keycloak-test-framework-diagnostics` keeps that evidence. For each failed test it writes a small directory with a summary page, the server log of that test, the received mail, LDAP dumps and, if you ask for it, the realm state. How to turn it on, the files, the settings, the CI snippets and how to add your own evidence are in [the diagnostics reference](../skills/keycloak-test-framework-extensions/references/diagnostics.md).

The evidence is taken right after the test method, **before** `@AfterEach`, the Framework's cleanup and a snapshot restore, so it shows the state the test failed in. A passing test leaves nothing. The directory is `target/kctf-diagnostics` (relative to the project, so every CI can collect it), and the console gets a short report of each failure.

## Narrowing the realm dump

A realm holds far more than a test touches, so the dump contains only what the test is concerned with ([the rules](../skills/keycloak-test-framework-extensions/references/diagnostics.md#settings)). Each entry carries `relatedBecause`, so you can see why it is there. `realm.json` leaves out the built-in authentication flows, client scopes and roles: what remains is what the test changed or added. Keycloak's own clients and service-account users do not count as created by the test. The dump is off by default because it asks the server for a lot, and the server may be what is broken.

## Keeping the directory in CI

The bundle is plain files, so any CI works: keep `target/kctf-diagnostics` (and `target/playwright`, which has the traces and screenshots of the same tests) when the job fails. [GitHub Actions and GitLab CI snippets](../skills/keycloak-test-framework-extensions/references/diagnostics.md#keep-it-in-ci) are in the reference. The GitLab syntax is GitLab's documented one; it has not been run against a GitLab instance in this repository.

Open `index.html` of a failed test from the job's artifact browser. In the job log the report of each failure is a collapsed section, written with the section markers GitLab CI and GitHub Actions each understand (selected by the `GITLAB_CI` and `GITHUB_ACTIONS` variables); any other CI gets plain delimited text.

A Gradle build sets `kctf.diagnostics.output.dir` to a directory under `build/`.

## Servers in a child process

The Quarkus and Undertow runtime adapters publish the path of the server's log file as the system property `kctf.server.log.file`. The diagnostics extension copies only the part written during the failed test. If a test fails before its method runs (a failing `@BeforeEach` or a setup error), only the log and a summary are written, because the test's resources may not exist.

## Limits

- A failure in `@BeforeAll` or in a class-level setup has no test method to attach to and is not collected.
- Only Keycloak resources injected by the Framework (`ManagedRealm`, `MailInbox`, ...) are visible to the sources. A resource you create yourself needs a source of its own.
- Log lines of a Keycloak running in the test JVM are taken from the JVM's loggers, so lines logged by other threads shortly after the failure may land in the next test's part.
