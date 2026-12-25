package io.github.wadahiro.keycloak.testframework.clock;

import java.io.IOException;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;

/**
 * Finds the classes to rewrite in one provider archive: every class that reads the system clock in an archive that
 * registers Keycloak providers, and in other archives those in the configured packages. A class that cannot be
 * rewritten is reported and left on the real clock, so that a server never fails to start because of this.
 */
public final class ProviderClockScan {
    /** Set to {@code false} to leave every provider on the real clock. */
    public static final String ENABLED = "kctf.provider-clock";
    /** Comma-separated package prefixes to rewrite in archives that register no providers, such as a helper library. */
    public static final String PACKAGES = "kctf.provider-clock.packages";

    private ProviderClockScan() { }

    public static boolean enabled() { return !"false".equalsIgnoreCase(System.getProperty(ENABLED, "true").trim()); }

    public static List<String> packages() {
        return Stream.of(System.getProperty(PACKAGES, "").split(",")).map(String::trim).filter(name -> !name.isEmpty())
                .map(name -> name.endsWith(".") ? name : name + ".").collect(Collectors.toList());
    }

    /** The internal names of the classes of this JAR or class directory that are to be rewritten. */
    public static Set<String> classes(Path archive) {
        Set<String> classes = new LinkedHashSet<>();
        try {
            if (Files.isDirectory(archive)) {
                scan(archive, archive, classes);
            } else {
                try (FileSystem jar = FileSystems.newFileSystem(archive, (ClassLoader) null)) {
                    scan(archive, jar.getPath("/"), classes);
                }
            }
        } catch (IOException | RuntimeException e) {
            warn("cannot read " + archive + ", its classes keep the real clock: " + e);
            classes.clear();
        }
        if (!classes.isEmpty()) {
            System.out.println("KCTF_CLOCK " + archive.getFileName() + ": " + classes.size()
                    + " class(es) follow Keycloak's clock (-D" + ENABLED + "=false turns this off)");
        }
        return classes;
    }

    /** The class with its system clock reads redirected. */
    public static byte[] rewrite(byte[] bytes) {
        ClassReader reader = new ClassReader(bytes);
        // Only the maximum stack and local sizes change: computing frames would load classes while defining one.
        ClassWriter writer = new ClassWriter(reader, ClassWriter.COMPUTE_MAXS);
        reader.accept(new ClockCallRewriter(writer), 0);
        return writer.toByteArray();
    }

    private static void scan(Path archive, Path root, Set<String> classes) throws IOException {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(root)) {
            // Includes META-INF/versions, the classes a multi-release JAR uses on newer JDKs.
            files = walk.filter(file -> file.toString().endsWith(".class")).collect(Collectors.toCollection(ArrayList::new));
        }
        boolean registers = registersProviders(root);
        List<String> packages = packages();
        boolean signed = signed(root);
        for (Path file : files) {
            try {
                byte[] bytes = Files.readAllBytes(file);
                ClassReader reader = new ClassReader(bytes);
                String name = reader.getClassName();
                if (!registers && packages.stream().noneMatch(name.replace('/', '.')::startsWith)) continue;
                ClockCallRewriter probe = new ClockCallRewriter(null);
                reader.accept(probe, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                if (!probe.found()) continue;
                if (signed) {
                    warn(archive.getFileName() + " is signed, so its classes keep the real clock");
                    return;
                }
                rewrite(bytes);
                classes.add(name);
            } catch (RuntimeException e) {
                // Such as a class file newer than this ASM reads.
                warn("cannot rewrite " + root.relativize(file) + " of " + archive.getFileName()
                        + ", it keeps the real clock: " + e);
            }
        }
    }

    private static boolean registersProviders(Path root) throws IOException {
        Path services = root.resolve("META-INF").resolve("services");
        if (!Files.isDirectory(services)) return false;
        try (Stream<Path> files = Files.list(services)) {
            return files.anyMatch(file -> file.getFileName().toString().startsWith("org.keycloak."));
        }
    }

    private static boolean signed(Path root) throws IOException {
        Path meta = root.resolve("META-INF");
        if (!Files.isDirectory(meta)) return false;
        try (Stream<Path> files = Files.list(meta)) {
            return files.anyMatch(file -> file.getFileName().toString().endsWith(".SF"));
        }
    }

    private static void warn(String message) { System.out.println("KCTF_CLOCK WARNING " + message); }
}
