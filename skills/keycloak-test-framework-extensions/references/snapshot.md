# Snapshot reset

Snapshot reset restores the Keycloak database and caches to a class-level baseline after each test method. Use it when tests change users, clients or realm settings and you do not want to write cleanup code.

With a runtime adapter it is included; on the embedded server add `keycloak-test-framework-snapshot` (test scope, see [setup](setup.md)). The distribution and remote servers are not supported. Snapshots work with the H2 database only, so do not select another with `option("db", ...)`.

## Example

```java
import io.github.wadahiro.keycloak.testframework.snapshot.ResetKeycloakState;
import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.realm.UserBuilder;

@KeycloakIntegrationTest
@ResetKeycloakState
public class ExampleIT {
    @InjectRealm(lifecycle = LifeCycle.CLASS, config = Fixture.class)
    ManagedRealm realm;

    public static class Fixture implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder builder) {
            return builder.users(UserBuilder.create("alice").enabled(true).password("password"));
        }
    }

    @Test
    void changeSomething() {
        var user = realm.admin().users().search("alice").get(0);
        user.setFirstName("changed");
        realm.admin().users().get(user.getId()).update(user);
        // The original data returns after this method.
    }
}
```

No further JUnit extension registration is needed. To replace the baseline once per class, call `snapshot.capture()` at the end of `@TestSetup`. The baseline is captured after the declarative resources and `@TestSetup`, and restored after the test, `@AfterEach` and the Framework's cleanup.

## API

All types are in `io.github.wadahiro.keycloak.testframework.snapshot`.

| Type | Use |
| --- | --- |
| `@ResetKeycloakState` | Class annotation: automatic reset |
| `@InjectSnapshot Snapshot snapshot` | Explicit control; also enables automatic reset |
| `snapshot.capture()` | Replaces the baseline (one per class, not nested) |
| `snapshot.restore()` | Restores it without consuming it |
| `snapshot.getLastRestoreMillis()` | Duration of the last restore |
| `SnapshotParticipant` | A resource implements `capture()` and `restore()` to join with its own state |
| `ClientSideResource` | Marker for resources without server state, allowed at any lifecycle |

## Rules

- Use CLASS lifecycle (the default) for stateful resources. METHOD resources, GLOBAL stateful resources and JUnit parallel execution are rejected.
- Do not call `dirty()` on managed resources while a baseline is in use.
- Do not use `updateWithCleanup()` or write reset scripts for database changes; restore covers them.
- Finish asynchronous work before the test method returns. A restore waits for requests in flight, so a request that never ends fails or stalls it.

## What is restored

- The whole database, including `master` and other realms, so do not share the server. IDs stay the same.
- Caches are cleared, and user and client sessions present at capture come back. Later sessions disappear.
- State of resources that implement `SnapshotParticipant`, such as the LDAP server; the mail inbox is emptied.

Not restored: time, external systems, files, JVM system properties and provider state held in memory. Access tokens already issued are not revoked.
The schema must stay as captured. A failed capture or restore makes the server unusable, so start a new test JVM.

On the Quarkus adapter, HTTP requests are held during restore from Keycloak 23, and scheduled tasks from 26. On 19–22 there is no request barrier, and on 19–25 scheduled work must be idle during restore.
