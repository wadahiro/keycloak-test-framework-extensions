# Troubleshooting

Find the message, apply the fix, and rerun. If nothing matches, read the server log first: adapter errors name its directory (`logs: ...`).

## Server does not start

| Message contains | Fix |
| --- | --- |
| `No Keycloak runtime classpath is prepared` | Run `keycloak-test-runtime:prepare` (or the build through `process-test-classes`); in an IDE, refresh the test classpath. |
| `does not match kc.test.runtime.version` | Select the same Keycloak version in the plugin's runtime artifact and in that property. |
| `is not configured; add the matching runtime artifact` | Add the runtime artifact for that release to the runtime plugin and prepare again. |
| `Set KEYCLOAK_JAVA_HOME`, `runtime requires JDK` | Point `KEYCLOAK_JAVA_HOME` at a JDK listed in [setup](setup.md). An IDE launch may not inherit the shell's environment. |
| `Unable to start the Quarkus Keycloak process` | Read the log in the named directory; a wrong server JDK and a provider that fails to load show up there. |

## Login and browser

| Message contains | Fix |
| --- | --- |
| `None of #username, input[name=username] was visible` (or password, OTP, button) | A custom theme or authenticator, or a different screen than expected. Look at the URL and the trace, then drive the screen: [browser login](browser-login.md). |
| `Could not fill`, `Could not click` | The selector matched nothing visible on the named URL, or the button stayed disabled. If the page enables it on leaving a field, drive the screen and `press("Tab")` before the click. |
| `redirected to the client without showing a login form` | An SSO session already exists. End the user's sessions, or use `loginForm().doLoginWithCookie()`. |
| `Could not start Playwright browser` | Run the [install command](browser-login.md#artifacts-and-browser-installation), which the message also prints. |
| `need Chromium` | A virtual passkey works only with `kctf.playwright.browser=chromium`. |

## Fixtures, providers and reset

| Message contains | Fix |
| --- | --- |
| `requires CLASS resources`, `cannot be combined with GLOBAL` | Snapshots need CLASS fixtures: [snapshot](snapshot.md). |
| `Snapshot was not activated` | Add `@ResetKeycloakState` (or an `@InjectSnapshot` field), on the embedded server or an adapter. |
| `ServerTime needs kc.test.server=embedded` | Use the embedded server or an adapter. |
| `cannot be deployed without a runtime adapter` | Deploy a theme directory or a Maven-built artifact, or add an adapter: [providers](providers.md). |
| `Provider file pattern matches` | Build the artifact first and make the glob match exactly one file. |
| `Unrecognized field` from the admin client | The server is older than the client. The adapters remove known fields, but not nested ones or ones without a rule: leave that field unset and report it to the extensions project. |

## Failures unrelated to the change

`NoClassDefFoundError: oracle/jdbc/OracleConnection ... [Error Occurred After Shutdown]` is logged when the embedded server stops; the tests are not affected.
Cast errors, `Unresolved compilation` or missing types can come from classes an IDE compiled into `target/`: run `mvn clean verify`.
To keep the server log, mail and realm state of a failing test, use the diagnostics extension: [diagnostics](diagnostics.md).
