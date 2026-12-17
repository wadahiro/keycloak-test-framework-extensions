package io.github.wadahiro.keycloak.testframework.runtimeplugin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class VersionOverrideTest {
    @Test
    void acceptsAnotherPatchOfTheSameSeries() {
        assertEquals("21.0.1", VersionOverride.validate("21.0.1", "21.0.2"));
        assertEquals("26.4.5", VersionOverride.validate("26.4.5", "26.4.7"));
    }

    @Test
    void rejectsAnotherMinorSeries() {
        var e = assertThrows(IllegalArgumentException.class, () -> VersionOverride.validate("26.6.0", "26.8.3"));
        assertTrue(e.getMessage().contains("26.8 series"), e.getMessage());
        assertThrows(IllegalArgumentException.class, () -> VersionOverride.validate("21.1.2", "21.0.2"));
    }

    @Test
    void rejectsQualifiedAndMalformedVersions() {
        for (String bad : new String[] {"21.0", "21.0.1-SNAPSHOT", "21.0.1.Final", "21.0.x", "", "v21.0.1"}) {
            assertThrows(IllegalArgumentException.class, () -> VersionOverride.validate(bad, "21.0.2"), bad);
        }
    }

    @Test
    void rejectsARuntimeWithoutAValidTestedVersion() {
        assertThrows(IllegalArgumentException.class, () -> VersionOverride.validate("21.0.1", null));
        assertThrows(IllegalArgumentException.class, () -> VersionOverride.validate("21.0.1", "21.0"));
    }

    @Test
    void reportsWhetherTheOverrideDiffersFromTheTestedVersion() {
        assertTrue(VersionOverride.differsFromTested("21.0.1", "21.0.2"));
        assertFalse(VersionOverride.differsFromTested("21.0.2", "21.0.2"));
    }

    @Test
    void readsQuarkusVersionFromAKeycloakParentPom() {
        assertEquals("3.27.0", VersionOverride.quarkusVersion("<properties><quarkus.version>3.27.0</quarkus.version></properties>"));
        assertNull(VersionOverride.quarkusVersion("<properties></properties>"));
    }
}
