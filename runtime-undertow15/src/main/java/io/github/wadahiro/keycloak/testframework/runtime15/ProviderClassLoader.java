package io.github.wadahiro.keycloak.testframework.runtime15;

import java.io.IOException;
import java.io.InputStream;
import java.net.JarURLConnection;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.URLConnection;
import java.security.CodeSigner;
import java.security.CodeSource;
import java.util.Enumeration;
import java.util.Set;
import java.util.jar.Manifest;
import io.github.wadahiro.keycloak.testframework.clock.ProviderClockScan;

/**
 * Class loader for provider dependencies, like a WildFly deployment's module: classes are found parent first, so
 * Keycloak's own classes come from the runtime, but Keycloak provider registrations
 * ({@code META-INF/services/org.keycloak.*}), theme descriptors and theme files are read from the dependency only, never
 * from the runtime's Keycloak jars. Other service registrations, such as a library's, still reach the runtime.
 *
 * <p>The classes named as following Keycloak's clock are rewritten while they are defined; the files stay unchanged.
 */
final class ProviderClassLoader extends URLClassLoader {
    static { registerAsParallelCapable(); }

    /** Internal names of the classes whose system clock reads are redirected. */
    private final Set<String> shifted;

    ProviderClassLoader(String name, URL[] urls, ClassLoader parent) { this(name, urls, parent, Set.of()); }

    ProviderClassLoader(String name, URL[] urls, ClassLoader parent, Set<String> shifted) {
        super(name, urls, parent);
        this.shifted = shifted;
    }

    @Override protected Class<?> findClass(String name) throws ClassNotFoundException {
        String path = name.replace('.', '/');
        URL resource = shifted.contains(path) ? findResource(path + ".class") : null;
        if (resource == null) return super.findClass(name);
        try {
            URLConnection connection = resource.openConnection();
            URL source = resource;
            Manifest manifest = null;
            if (connection instanceof JarURLConnection) {
                source = ((JarURLConnection) connection).getJarFileURL();
                manifest = ((JarURLConnection) connection).getManifest();
            } else {
                String file = resource.toString();
                source = new URL(file.substring(0, file.length() - path.length() - ".class".length()));
            }
            byte[] bytes;
            try (InputStream in = connection.getInputStream()) {
                bytes = ProviderClockScan.rewrite(in.readAllBytes());
            }
            definePackageOf(name, manifest, source);
            return defineClass(name, bytes, 0, bytes.length, new CodeSource(source, (CodeSigner[]) null));
        } catch (IOException e) {
            throw new ClassNotFoundException(name, e);
        }
    }

    private void definePackageOf(String className, Manifest manifest, URL source) {
        int dot = className.lastIndexOf('.');
        if (dot < 0) return;
        String name = className.substring(0, dot);
        if (getDefinedPackage(name) != null) return;
        try {
            if (manifest != null) definePackage(name, manifest, source);
            else definePackage(name, null, null, null, null, null, null, null);
        } catch (IllegalArgumentException alreadyDefined) {
            // Another thread defined it first.
        }
    }

    static boolean local(String name) {
        return name.startsWith("META-INF/services/org.keycloak.") || name.equals("META-INF/keycloak-themes.json")
                || name.startsWith("theme/") || name.startsWith("theme-resources/");
    }

    @Override public URL getResource(String name) { return local(name) ? findResource(name) : super.getResource(name); }

    @Override public Enumeration<URL> getResources(String name) throws IOException {
        return local(name) ? findResources(name) : super.getResources(name);
    }
}
