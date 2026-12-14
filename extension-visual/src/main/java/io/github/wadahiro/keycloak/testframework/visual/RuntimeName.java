package io.github.wadahiro.keycloak.testframework.visual;

import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Enumeration;
import java.util.Properties;

/**
 * Names the baseline directory after the Keycloak major version, for example {@code keycloak-26}. The version comes from
 * a runtime adapter's descriptor when there is one, otherwise from the Keycloak libraries on the test class path (the
 * Framework's own server), otherwise the directory is {@code default}.
 */
final class RuntimeName {
    private RuntimeName() {}

    static String detect(String override) {
        if (override != null && !override.isEmpty()) return override;
        int[] best = null;
        try {
            Enumeration<URL> urls = RuntimeName.class.getClassLoader().getResources("META-INF/keycloak-test-runtime.properties");
            while (urls.hasMoreElements()) {
                Properties p = new Properties();
                try (InputStream in = urls.nextElement().openStream()) {
                    p.load(in);
                }
                int[] v = parse(p.getProperty("version"));
                if (v != null && (best == null || compare(v, best) > 0)) best = v;
            }
        } catch (IOException e) {
            // fall through to the default
        }
        if (best == null) best = parse(libraryVersion());
        return best == null ? "default" : "keycloak-" + best[0];
    }

    /** {@code org.keycloak.common.Version.VERSION}, read reflectively so keycloak-common is not a dependency. */
    private static String libraryVersion() {
        try {
            Object v = Class.forName("org.keycloak.common.Version").getField("VERSION").get(null);
            return v == null ? null : v.toString();
        } catch (ReflectiveOperationException | LinkageError e) {
            return null;
        }
    }

    static int[] parse(String version) {
        if (version == null) return null;
        String[] parts = version.trim().split("[.-]");
        int[] v = new int[3];
        try {
            for (int i = 0; i < 3 && i < parts.length; i++) v[i] = Integer.parseInt(parts[i]);
        } catch (NumberFormatException e) {
            return null;
        }
        return v;
    }

    private static int compare(int[] a, int[] b) {
        for (int i = 0; i < 3; i++) if (a[i] != b[i]) return Integer.compare(a[i], b[i]);
        return 0;
    }
}
