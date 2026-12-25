package io.github.wadahiro.keycloak.testframework.clock;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Calendar;
import org.keycloak.common.util.Time;

/** What rewritten provider code reads instead of the system clock: the real time plus the offset of Keycloak's Time. */
public final class ShiftedClock extends Clock {
    private final Clock real;

    private ShiftedClock(Clock real) { this.real = real; }

    private static long offsetMillis() { return Time.getOffset() * 1000L; }

    public static long currentTimeMillis() { return System.currentTimeMillis() + offsetMillis(); }

    public static Clock systemUTC() { return new ShiftedClock(Clock.systemUTC()); }

    public static Clock systemDefaultZone() { return new ShiftedClock(Clock.systemDefaultZone()); }

    public static Clock system(ZoneId zone) { return new ShiftedClock(Clock.system(zone)); }

    /** Moves a calendar that was just created from the system clock. */
    public static void shift(Calendar calendar) { calendar.setTimeInMillis(calendar.getTimeInMillis() + offsetMillis()); }

    public static Calendar shifted(Calendar calendar) {
        shift(calendar);
        return calendar;
    }

    @Override public ZoneId getZone() { return real.getZone(); }

    @Override public Clock withZone(ZoneId zone) { return new ShiftedClock(real.withZone(zone)); }

    @Override public Instant instant() { return real.instant().plusMillis(offsetMillis()); }

    @Override public long millis() { return real.millis() + offsetMillis(); }

    @Override public boolean equals(Object other) {
        return other instanceof ShiftedClock && real.equals(((ShiftedClock) other).real);
    }

    @Override public int hashCode() { return real.hashCode(); }
}
