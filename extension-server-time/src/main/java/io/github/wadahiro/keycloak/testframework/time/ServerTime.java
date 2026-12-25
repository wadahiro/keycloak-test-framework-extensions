package io.github.wadahiro.keycloak.testframework.time;

import java.time.Duration;

/**
 * Controls time in the Keycloak server under test, the same way on every supported release. Inject it with
 * {@link InjectServerTime}. The offset is set back to zero after each test method.
 */
public interface ServerTime {
    /**
     * Moves Keycloak's clock this far from the real time, replacing an earlier offset. Tokens, sessions, events and other
     * data that Keycloak dates with its own clock age accordingly, and for a positive offset so do the lifespans of its embedded
     * Infinispan caches. The test JVM's {@code org.keycloak.common.util.Time} gets the same offset, so that admin clients renew
     * their tokens in time. The offset has a resolution of one second. Scheduled tasks do not run earlier because of it; see
     * {@link #runScheduledTask}.
     */
    void set(Duration offset);

    /** {@link #set(Duration)} in seconds. */
    default void set(int seconds) {
        set(Duration.ofSeconds(seconds));
    }

    /** The offset that was last set, {@link Duration#ZERO} if the server runs on real time. */
    Duration get();

    /** Sets the offset back to zero. */
    default void reset() {
        set(Duration.ZERO);
    }

    /**
     * Runs one of Keycloak's scheduled tasks now and waits for it, then schedules it again at its usual interval. The name
     * is the one the task was registered with in the server's timer, such as {@code ClearExpiredEvents}.
     *
     * @throws IllegalStateException if no task has that name, or the task could not be run. Errors that Keycloak's task
     *         runner catches itself only appear in the server log.
     */
    void runScheduledTask(String name);
}
