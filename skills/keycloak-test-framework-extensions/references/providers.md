# Custom providers, themes and server time

This reference covers deploying your own providers and themes to the test server, passing SPI options, and moving Keycloak's clock.

Contents: [deploy](#deploy-a-provider), [provider files](#provider-files), [SPI options](#spi-options), [class loading](#undertow-15-class-loading), [endpoints](#call-your-rest-endpoint), [server time](#server-time-and-scheduled-tasks).

## Deploy a provider

Declare providers in a server configuration and select it with `@KeycloakIntegrationTest(config = ServerConfig.class)`:

```java
import org.keycloak.testframework.server.KeycloakServerConfig;
import org.keycloak.testframework.server.KeycloakServerConfigBuilder;

public final class ServerConfig implements KeycloakServerConfig {
    @Override
    public KeycloakServerConfigBuilder configure(KeycloakServerConfigBuilder config) {
        return config.dependencyCurrentProject()     // the test module's main classes and META-INF/services
                .spiOption("realm-restapi-extension", "my-provider", "endpoint", "http://localhost:8089");
    }
}
```

| Source of the provider | How |
| --- | --- |
| The test module's main sources | `config.dependencyCurrentProject()` |
| A Maven artifact | `config.dependency("com.example", "my-keycloak-provider")`: one JAR, without transitive dependencies |
| Files on disk | `ProviderFiles.add(config, "../example/target/example-*.jar")` |

Keep the SPI in its own module when it targets another Keycloak API version. Provider changes need a new server process; there is no hot deployment.

## Provider files

`io.github.wadahiro.keycloak.testframework.providers.ProviderFiles` (artifact `keycloak-test-framework-provider-files`; both adapters bring it, on the embedded server add it) deploys build output: a JAR, a classes directory, a theme directory or, on Keycloak 15, an EAR.

- `add(config, String...)` and `add(config, Path...)` return the builder.
- Relative paths resolve against the working directory (the module directory under Surefire and Failsafe).
- The last path segment may be a glob (`*`, `?`, `[...]`, `{...}`), which must match exactly one file; a missing file or a second match fails.
- When a sibling module builds the file, declare it as a `test` dependency so Maven builds it first.
- Files deploy after all `dependency(...)` artifacts, in the order added. On Undertow 15 a later deployment replaces an earlier factory with the same SPI and id; on Quarkus do not rely on an order.

| Input | Undertow 15 | Quarkus (19–26) | Embedded server |
| --- | --- | --- | --- |
| JAR or classes directory | Deployed | Added to `providers/` (add library JARs too) | Only Maven-built output of a test dependency |
| Theme directory | Deployed | Added to `providers/` | One directory containing `theme/` |
| EAR | Deployed | Rejected | Rejected |

On the embedded server, files outside a Maven module's `target` directory also fail, except the theme directory.

## SPI options

- `spiOption(spi, provider, key, value)` works on every release; the factory reads it from the `Config.Scope` given to `init`.
- Choose a default provider with `option("spi-<spi>--provider", id)`. Before 26.3 the adapter rewrites `--` to `-`.
- The Quarkus adapter applies options to the build step and the running server, so build-time options such as `features` work.
- Undertow 15 writes SPI options into its JSON configuration as `<spi>.<provider>.<key>` and rejects other server options and feature flags, except `proxy-headers=xforwarded`.

## Undertow 15 class loading

Classes are found parent first, Keycloak before the provider. `META-INF/services/org.keycloak.*`, `META-INF/keycloak-themes.json`, `theme/` and `theme-resources/` are read from the provider only.
SPI definitions (`org.keycloak.provider.Spi`), themes and theme resources in provider JARs are deployed too.
A factory with the id of a built-in one replaces it; the child's `server.log` records `KCTF_PROVIDER OVERRIDE`.

## Call your REST endpoint

A `RealmResourceProvider` using `AppAuthManager.BearerTokenAuthenticator` accepts tokens of the realm it is called in. The injected admin client logs in to `master`, so its token gets 401 on a test realm.
Request a token in the test realm (for example client credentials of a client with service accounts enabled) and send it with `@InjectHttpClient HttpClient` (Apache HttpClient: `HttpGet` is in `org.apache.http.client.methods`):

```java
var get = new HttpGet(realm.getBaseUrl() + "/my-provider/resource");
get.setHeader("Authorization", "Bearer " + serviceAccountToken);
```

## Server time and scheduled tasks

Use `ServerTime` to age tokens and data or to run a scheduled task now; no test provider is needed.
The adapters include it; on the embedded server add `keycloak-test-framework-server-time` (test scope).

```java
import io.github.wadahiro.keycloak.testframework.time.InjectServerTime;
import io.github.wadahiro.keycloak.testframework.time.ServerTime;

@InjectServerTime
ServerTime time;

@Test
void expiredEventsAreRemoved() {
    // ... record events in a realm that expires them after 60 seconds ...
    time.set(Duration.ofHours(1));
    time.runScheduledTask("ClearExpiredEvents");
    assertTrue(realm.admin().getEvents().isEmpty());
}
```

| `ServerTime` | |
| --- | --- |
| `set(Duration)`, `set(int seconds)` | Replaces the offset from real time (one-second resolution) |
| `get()`, `reset()` | The current offset; back to zero |
| `runScheduledTask(name)` | Runs the task with that timer name and waits up to 25 seconds; unknown names throw `IllegalStateException` |

- The offset is reset when each test method returns.
- Tokens issued before a forward move expire with it: request new ones. Admin clients renew themselves.
- Scheduled tasks do not run earlier because the clock moved.
- Infinispan cache lifespans follow forward moves only. Session caches stay on real time, so an expired session can still be listed until clean-up removes it.
- Expired cache entries do not come back when you go back in time.
- Lock and network timeouts, remote Infinispan, cache stores and the database clock stay on real time.
- Errors inside a `ScheduledTask` are only logged, so assert on the task's effect. A cluster-aware task that the timer is already running is skipped.

Providers that read the system clock (`Instant.now()`, `new Date()`, `System.currentTimeMillis()` and similar) follow the offset too: their bytecode is rewritten in memory, and the log prints `KCTF_CLOCK`.
Reflection, scripts, `System.nanoTime()`, library code and signed JARs keep real time. Do not add `Time.getOffset()` to a system clock reading yourself; use `Time.currentTimeMillis()`.

| Property (test JVM) | Effect |
| --- | --- |
| `-Dkctf.provider-clock=false` | Rewrites nothing |
| `-Dkctf.provider-clock.packages=com.example.util` | Also rewrites these comma-separated packages in dependencies that register no Keycloak provider |

On the embedded server, Maven must be able to resolve `keycloak-test-framework-provider-clock-deployment` when the server starts.
