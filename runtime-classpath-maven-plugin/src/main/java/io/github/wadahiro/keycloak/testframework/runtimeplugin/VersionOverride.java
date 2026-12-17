package io.github.wadahiro.keycloak.testframework.runtimeplugin;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Validates a user-selected Keycloak patch version against the version a runtime artifact was tested with. */
final class VersionOverride {
    private static final Pattern VERSION = Pattern.compile("(\\d+)\\.(\\d+)\\.(\\d+)");
    private static final Pattern QUARKUS_VERSION = Pattern.compile("<quarkus\\.version>([^<]+)</quarkus\\.version>");

    private VersionOverride() {
    }

    /**
     * Returns the override when it is a plain {@code major.minor.patch} version of the same series as the tested version.
     * Qualifiers are rejected because the launcher compares numeric version parts.
     */
    static String validate(String override, String tested) {
        if (!VERSION.matcher(override).matches()) {
            throw new IllegalArgumentException("keycloakVersion must be a plain major.minor.patch version, but was '" + override + "'");
        }
        if (tested == null || !VERSION.matcher(tested).matches()) {
            throw new IllegalArgumentException("The runtime artifact declares no valid version to compare '" + override + "' with: " + tested);
        }
        if (!series(override).equals(series(tested))) {
            throw new IllegalArgumentException("keycloakVersion " + override + " is not in the " + series(tested)
                    + " series this runtime artifact supports (tested with " + tested
                    + "). Select the keycloak-test-runtime-* artifact for the " + series(override) + " series instead.");
        }
        return override;
    }

    static boolean differsFromTested(String override, String tested) {
        return !override.equals(tested);
    }

    /** Extracts {@code quarkus.version} from the text of a {@code keycloak-parent} POM. */
    static String quarkusVersion(String parentPom) {
        Matcher matcher = QUARKUS_VERSION.matcher(parentPom);
        return matcher.find() ? matcher.group(1).trim() : null;
    }

    private static String series(String version) {
        Matcher matcher = VERSION.matcher(version);
        matcher.matches();
        return matcher.group(1) + "." + matcher.group(2);
    }
}
