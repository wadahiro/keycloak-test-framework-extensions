package io.github.wadahiro.keycloak.testframework.quarkus;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RuntimeDescriptorTest {
    @Test
    void warnsWhenThePreparedVersionIsNotTheTestedOne() {
        var descriptor = new RuntimeDescriptor("21.0.1", 17, "Main", "cp", "21.0.2", null);
        String warning = descriptor.untestedVersionWarning();
        assertTrue(warning.contains("21.0.1") && warning.contains("21.0.2"), warning);
    }

    @Test
    void staysQuietForTheTestedVersionOrAnOlderDescriptor() {
        assertNull(new RuntimeDescriptor("21.0.2", 17, "Main", "cp", "21.0.2", null).untestedVersionWarning());
        assertNull(new RuntimeDescriptor("21.0.2", 17, "Main", "cp", null, null).untestedVersionWarning());
    }

    @Test
    void runsOnAnyListedJdk(@TempDir Path home) throws Exception {
        var descriptor = new RuntimeDescriptor("26.8.3", 25, "Main", "cp", null, "17,21,25");
        assertEquals(17, descriptor.verifyServerJava(jdk(home, "17.0.12")));
        assertEquals(25, descriptor.verifyServerJava(jdk(home, "25")));
        var refused = assertThrows(IllegalArgumentException.class, () -> descriptor.verifyServerJava(jdk(home, "24.0.1")));
        assertTrue(refused.getMessage().contains("17 or 21 or 25"), refused.getMessage());
    }

    @Test
    void runsOnlyOnItsJdkWhenNoneAreListed(@TempDir Path home) throws Exception {
        var descriptor = new RuntimeDescriptor("24.0.5", 17, "Main", "cp", null, null);
        assertEquals(17, descriptor.verifyServerJava(jdk(home, "17.0.12")));
        assertThrows(IllegalArgumentException.class, () -> descriptor.verifyServerJava(jdk(home, "21.0.4")));
    }

    private static Path jdk(Path home, String version) throws IOException {
        Files.writeString(home.resolve("release"), "JAVA_VERSION=\"" + version + "\"\n");
        return home;
    }
}
