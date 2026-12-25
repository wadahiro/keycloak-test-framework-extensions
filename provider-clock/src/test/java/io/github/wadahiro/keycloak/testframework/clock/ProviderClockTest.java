package io.github.wadahiro.keycloak.testframework.clock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.keycloak.common.util.Time;

class ProviderClockTest {
    private static final String PREFIX = ProviderClockTest.class.getPackageName() + ".ClockReadingSample";
    private static final long DAY = 86_400_000;
    private static final String SERVICES = "META-INF/services/org.keycloak.events.EventListenerProviderFactory";

    @TempDir Path temp;

    @AfterEach void reset() {
        Time.setOffset(0);
        System.clearProperty(ProviderClockScan.PACKAGES);
    }

    @SuppressWarnings("unchecked")
    @Test void everyReadingFollowsTheOffset() throws Exception {
        var loader = new ClassLoader(getClass().getClassLoader()) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (!name.startsWith(PREFIX)) return super.loadClass(name, resolve);
                Class<?> loaded = findLoadedClass(name);
                if (loaded != null) return loaded;
                byte[] bytes = ProviderClockScan.rewrite(bytes(name.replace('.', '/') + ".class"));
                return defineClass(name, bytes, 0, bytes.length);
            }
        };
        Class<?> sample = loader.loadClass(PREFIX);
        var call = (Callable<Map<String, Long>>) sample.getDeclaredConstructor().newInstance();
        for (long days : new long[] {0, 40, -40}) {
            Time.setOffset((int) (days * 86_400));
            call.call().forEach((name, value) -> {
                long offset = value - System.currentTimeMillis();
                assertTrue(Math.abs(offset - days * DAY) < 60_000, name + " is " + offset + " ms off at " + days + " days");
            });
            for (long day : (long[]) sample.getMethod("days").invoke(null)) {
                assertTrue(Math.abs(day - LocalDate.now().toEpochDay() - days) <= 1, "day " + day);
            }
        }
    }

    @Test void selectsArchivesThatRegisterProviders() throws Exception {
        String name = PREFIX.replace('.', '/');
        assertTrue(ProviderClockScan.classes(jar("provider.jar", Map.of(SERVICES, new byte[0]))).contains(name));
        assertEquals(Set.of(), ProviderClockScan.classes(jar("library.jar", Map.of())));
        System.setProperty(ProviderClockScan.PACKAGES, ProviderClockTest.class.getPackageName());
        assertTrue(ProviderClockScan.classes(jar("listed.jar", Map.of())).contains(name));
    }

    @Test void leavesWhatItCannotRewrite() throws Exception {
        assertEquals(Set.of(), ProviderClockScan.classes(jar("signed.jar",
                Map.of(SERVICES, new byte[0], "META-INF/TEST.SF", "x".getBytes(StandardCharsets.UTF_8)))));
        // A class file from a future Java release.
        byte[] future = bytes(PREFIX.replace('.', '/') + ".class");
        future[6] = 0x7f;
        Path archive = jar("future.jar", Map.of(SERVICES, new byte[0], "future/Future.class", future));
        assertTrue(ProviderClockScan.classes(archive).contains(PREFIX.replace('.', '/')));
        assertEquals(Set.of(), ProviderClockScan.classes(temp.resolve("missing.jar")));
    }

    /** A JAR with the sample class and the given entries. */
    private Path jar(String file, Map<String, byte[]> entries) throws Exception {
        Map<String, byte[]> all = new LinkedHashMap<>(entries);
        all.put(PREFIX.replace('.', '/') + ".class", bytes(PREFIX.replace('.', '/') + ".class"));
        Path path = temp.resolve(file);
        try (OutputStream out = Files.newOutputStream(path); JarOutputStream jar = new JarOutputStream(out)) {
            for (var entry : all.entrySet()) {
                jar.putNextEntry(new JarEntry(entry.getKey()));
                jar.write(entry.getValue());
                jar.closeEntry();
            }
        }
        return path;
    }

    private static byte[] bytes(String resource) {
        try (InputStream in = ProviderClockTest.class.getClassLoader().getResourceAsStream(resource)) {
            return in.readAllBytes();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
