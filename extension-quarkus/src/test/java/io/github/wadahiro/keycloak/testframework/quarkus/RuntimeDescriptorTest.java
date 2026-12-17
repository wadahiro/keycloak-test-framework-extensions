package io.github.wadahiro.keycloak.testframework.quarkus;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class RuntimeDescriptorTest {
    @Test
    void warnsWhenThePreparedVersionIsNotTheTestedOne() {
        var descriptor = new RuntimeDescriptor("21.0.1", 17, "Main", "cp", "21.0.2");
        String warning = descriptor.untestedVersionWarning();
        assertTrue(warning.contains("21.0.1") && warning.contains("21.0.2"), warning);
    }

    @Test
    void staysQuietForTheTestedVersionOrAnOlderDescriptor() {
        assertNull(new RuntimeDescriptor("21.0.2", 17, "Main", "cp", "21.0.2").untestedVersionWarning());
        assertNull(new RuntimeDescriptor("21.0.2", 17, "Main", "cp", null).untestedVersionWarning());
    }
}
