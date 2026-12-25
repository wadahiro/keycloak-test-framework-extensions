package io.github.wadahiro.keycloak.testframework.clock;

import java.time.Clock;
import java.time.Instant;
import java.time.InstantSource;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.chrono.JapaneseDate;
import java.util.Calendar;
import java.util.Date;
import java.util.GregorianCalendar;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/** Every way of reading the system clock that is rewritten. Loaded by the test as bytes, rewritten and unchanged. */
public class ClockReadingSample implements Callable<Map<String, Long>> {
    private static final Clock HELD = Clock.systemDefaultZone();

    static final class Stamp extends Date { }

    static final class Diary extends GregorianCalendar { }

    interface Source {
        static Supplier<Instant> now() { return Instant::now; }
    }

    @Override public Map<String, Long> call() {
        ZoneId zone = ZoneId.systemDefault();
        Map<String, Long> read = new LinkedHashMap<>();
        read.put("millis", System.currentTimeMillis());
        read.put("instant", Instant.now().toEpochMilli());
        read.put("zoned", ZonedDateTime.now().toInstant().toEpochMilli());
        read.put("zoned-in-zone", ZonedDateTime.now(ZoneOffset.UTC).toInstant().toEpochMilli());
        read.put("offset", OffsetDateTime.now().toInstant().toEpochMilli());
        read.put("local", LocalDateTime.now().atZone(zone).toInstant().toEpochMilli());
        read.put("system-utc", Clock.systemUTC().millis());
        read.put("system-zone", Clock.system(ZoneOffset.UTC).instant().toEpochMilli());
        read.put("held", HELD.millis());
        read.put("instant-source", InstantSource.system().millis());
        read.put("date", new Date().getTime());
        read.put("date-subclass", new Stamp().getTime());
        read.put("calendar", Calendar.getInstance().getTimeInMillis());
        read.put("gregorian", new GregorianCalendar().getTimeInMillis());
        read.put("gregorian-subclass", new Diary().getTimeInMillis());
        Supplier<Instant> instants = Instant::now;
        Supplier<Date> dates = Date::new;
        Supplier<Calendar> calendars = GregorianCalendar::new;
        LongSupplier millis = System::currentTimeMillis;
        read.put("instant-reference", instants.get().toEpochMilli());
        read.put("date-reference", dates.get().getTime());
        read.put("calendar-reference", calendars.get().getTimeInMillis());
        read.put("millis-reference", millis.getAsLong());
        read.put("interface-reference", Source.now().get().toEpochMilli());
        return read;
    }

    /** Dates alone: an offset of days changes them. */
    public static long[] days() {
        return new long[] {LocalDate.now().toEpochDay(), JapaneseDate.now().toEpochDay()};
    }
}
