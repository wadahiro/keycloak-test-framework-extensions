# Server time and scheduled tasks

`ServerTime` moves Keycloak's clock and runs Keycloak's scheduled tasks on demand.
The same test code works on the Framework's embedded server, on Keycloak 19 to 26 through the Quarkus adapter and on Keycloak 15.0.2 through the Undertow adapter, so it does not change when you upgrade Keycloak.

The adapters bring the API with them. On the embedded server, add `keycloak-test-framework-server-time` with test scope.

```java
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

## Moving the clock

`set` moves Keycloak's own clock (`org.keycloak.common.util.Time`), and, for a positive offset, the clock that Keycloak's embedded Infinispan measures cache lifespans and idle times with.
A negative offset moves only Keycloak's clock. The session caches always stay on real time, because Keycloak judges the expiry of sessions with its own clock.
An expired session can therefore still be listed, for example by the admin API, until Keycloak's clean-up task removes it.
The system clock is not changed (for your providers, see [below](#providers-that-read-the-system-clock)). The same class in the test JVM gets the same offset, so test code that reads Keycloak's `Time` agrees with the server.
The offset has a resolution of one second.
The offset is set back to zero as soon as each test method returns, so `@AfterEach` methods and resource cleanup run on real time.
An offset set outside a test method, for example in `@BeforeEach` of a test that then fails there, is reset by the resource cleanup instead.

- Tokens issued before the clock moved expire with it, so request new tokens in the test. Admin clients need no care: they read the test JVM's clock and renew their tokens themselves.
- Scheduled tasks do not run earlier because the clock moved. Run them with `runScheduledTask`.
- Going back does not bring anything back: a cache entry that expired while the clock was ahead is gone.
- What was written while the clock was ahead lives that much longer once it is back on real time.
- Lock and network timeouts, a remote Infinispan server and cache stores keep real time. Clusters of several nodes are not covered.

## Providers that read the system clock

A provider written with `ZonedDateTime.now()`, `Instant.now()`, `new Date()`, `System.currentTimeMillis()` or the like reads the system clock, not Keycloak's `Time`.
`ServerTime` moves these too: when the test server starts, the calls in your provider classes are redirected to read the real time plus Keycloak's offset.
This is on by default, on every server `ServerTime` supports, and needs nothing in the test.
The server log names what was rewritten:

```
KCTF_CLOCK my-provider.jar: 3 class(es) follow Keycloak's clock (-Dkctf.provider-clock=false turns this off)
```

The rewriting happens in memory; your JAR files and class directories are not changed.
With the offset at zero the rewritten calls return the real time, but the bytecode under test differs from the one you ship.

| Property (test JVM) | Effect |
|---|---|
| `-Dkctf.provider-clock=false` | Rewrites nothing. |
| `-Dkctf.provider-clock.packages=com.example.util` | Also rewrites these packages in provider dependencies that register no Keycloak provider, such as a helper library. Comma-separated. |

Rewritten are, in archives that register Keycloak providers (`META-INF/services/org.keycloak.*`):

- `System.currentTimeMillis()`
- `now()` and `now(ZoneId)` of the `java.time` types
- `Clock.systemUTC()`, `Clock.systemDefaultZone()`, `Clock.system(ZoneId)` and `InstantSource.system()`
- `new Date()`, `new GregorianCalendar()` and `Calendar.getInstance(...)`
- method references to these, such as `Instant::now` and `Date::new`

These keep the real time:

- reflective calls, scripts, and `new GregorianCalendar(zone)` or `(locale)`
- `System.nanoTime()`, and therefore caches and timeouts built on it
- the database's own `now()`, and external systems
- libraries your provider depends on, and Keycloak's own code that reads the system clock directly
- a signed JAR, and a class file newer than the bytecode library of that Keycloak reads; the server log warns about both

A provider that adds `Time.getOffset()` to a system clock reading itself gets the offset twice; use `Time.currentTimeMillis()` instead, which is not rewritten.
The server must be able to resolve `keycloak-test-framework-provider-clock-deployment` from your Maven repositories when it starts, on the embedded server. The Quarkus adapter takes it from the test classpath.

## Running a scheduled task

The name is the one the task has in Keycloak's timer, such as `ClearExpiredEvents`; it can differ between releases.
A task of your own provider works too, under the name you passed to `TimerProvider.schedule` or `scheduleTask`.
An unknown name throws `IllegalStateException`.
The call waits up to 25 seconds for the task. If the timer happens to be running the same cluster-aware task at that moment, Keycloak skips the second run.
Keycloak's runner for `ScheduledTask` catches the task's errors itself, so assert on what the task changes; the error is in the server log.
