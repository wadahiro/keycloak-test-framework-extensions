package io.github.wadahiro.keycloak.testframework.quarkus;

import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.nio.file.StandardCopyOption;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.net.URLClassLoader;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.eclipse.aether.artifact.DefaultArtifact;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;
import java.util.jar.JarOutputStream;
import javax.tools.ToolProvider;
import io.quarkus.bootstrap.app.AugmentAction;
import io.quarkus.bootstrap.app.AdditionalDependency;
import io.quarkus.bootstrap.app.CuratedApplication;
import io.quarkus.bootstrap.app.QuarkusBootstrap;
import io.github.wadahiro.keycloak.testframework.snapshot.control.SnapshotControl;
import io.quarkus.bootstrap.app.RunningQuarkusApplication;
import io.quarkus.bootstrap.app.StartupAction;
import io.quarkus.bootstrap.model.ApplicationModel;
import io.quarkus.bootstrap.resolver.BootstrapAppModelResolver;
import io.quarkus.bootstrap.resolver.maven.MavenArtifactResolver;
import io.quarkus.bootstrap.workspace.WorkspaceModule;
import io.quarkus.bootstrap.workspace.WorkspaceModuleId;
import io.quarkus.bootstrap.workspace.ArtifactSources;
import io.quarkus.bootstrap.workspace.SourceDir;
import io.quarkus.maven.dependency.Dependency;
import io.quarkus.maven.dependency.DependencyBuilder;
import io.quarkus.runtime.configuration.QuarkusConfigFactory;
import org.eclipse.microprofile.config.spi.ConfigProviderResolver;

public class QuarkusServer {
    public static void main(String[] args) throws Exception {
        System.out.println("KCTF_CHILD_JAVA=" + Runtime.version().feature());
        System.setProperty("quarkus.http.test-port", System.getenv().getOrDefault("KCTF_HTTP_TEST_PORT", "18080"));
        System.setProperty("quarkus.http.test-ssl-port", System.getenv().getOrDefault("KCTF_HTTPS_TEST_PORT", "18443"));
        System.setProperty("quarkus.arc.unremovable-types", "io.vertx.ext.web.Router");
        System.setProperty("java.util.concurrent.ForkJoinPool.common.threadFactory", "io.quarkus.bootstrap.forkjoin.QuarkusForkJoinWorkerThreadFactory");
        String port = System.getenv().getOrDefault("KC_PORT", "18080");
        int versionMajor = Integer.parseInt(System.getenv().getOrDefault("KCTF_KEYCLOAK_VERSION", "26.8.3").split("[.]", 2)[0]);
        Path home = Path.of(System.getenv().getOrDefault("KCTF_HOME_DIR",
                Path.of(System.getProperty("java.io.tmpdir"), "kc-quarkus-test-home").toString()));
        Files.createDirectories(home);
        List<Path> providerArchives = installProviderDependencies(home);
        if (System.getenv(PROVIDER_CLOCK_JARS) != null) {
            // The provider clock's build step cannot tell these from Keycloak's own archives.
            System.setProperty("kctf.provider-clock.archives", providerArchives.stream().map(Path::toString)
                    .collect(java.util.stream.Collectors.joining(java.io.File.pathSeparator)));
        }
        Path timerProvider = versionMajor >= 23 ? installRequestGateArchive(home, versionMajor >= 26) : null;
        String[] kcArgs = args.length == 0 ? new String[] {"start-dev", "--db=dev-mem", "--http-port=" + port,
                "--hostname-strict=false", "--http-enabled=true", "--bootstrap-admin-client-id=temp-admin",
                "--bootstrap-admin-client-secret=mysecret", "--bootstrap-admin-username=admin", "--bootstrap-admin-password=admin"} : args;
        ApplicationModel model = resolveApplicationModel();
        QuarkusBootstrap.Builder builder = QuarkusBootstrap.builder()
                .setExistingModel(model)
                .setApplicationRoot(model.getApplicationModule().getModuleDir().toPath())
                .setTargetDirectory(model.getApplicationModule().getModuleDir().toPath())
                .setIsolateDeployment(true)
                .setFlatClassPath(true)
                .setMode(QuarkusBootstrap.Mode.TEST);
        if (timerProvider != null) builder.addAdditionalApplicationArchive(new AdditionalDependency(timerProvider, false, true));
        for (Path providerArchive : providerArchives) {
            builder.addAdditionalApplicationArchive(new AdditionalDependency(providerArchive, false, true));
        }
        String providerClock = System.getenv(PROVIDER_CLOCK_JARS);
        if (providerClock != null) addProviderClock(builder, providerClock.split(java.util.regex.Pattern.quote(java.io.File.pathSeparator)));
        setKeycloakHome(home);
        CuratedApplication curated = builder.build().bootstrap();
        AugmentAction augmentor = curated.createAugmentor();
        prepareCli(System.getenv().getOrDefault("KCTF_KEYCLOAK_VERSION", "26.8.3"), kcArgs);
        StartupAction startupAction = augmentor.createInitialRuntimeApplication();
        RunningQuarkusApplication application = startupAction.runMainClass(kcArgs);
        QuarkusRequestGate requestGate = new QuarkusRequestGate();
        if (versionMajor >= 23) {
            requestGate.bind(application);
            requestGate.install(application);
        }
        else System.out.println("KCTF_REQUEST_GATE_DISABLED keycloak=" + versionMajor);
        SnapshotControl snapshot = new SnapshotControl(application, requestGate, versionMajor >= 26);
        System.out.println("KCTF_SERVER_STARTED port=" + port);
        try (BufferedReader input = new BufferedReader(new InputStreamReader(System.in))) {
            for (String line; (line = input.readLine()) != null;) {
                if ("STOP".equals(line)) break;
                String[] fields = line.split(" ", -1);
                if (fields.length == 3 && (fields[0].equals("TIME_OFFSET") || fields[0].equals("RUN_TASK"))) {
                    timeCommand(snapshot, fields[0], fields[1], fields[2]);
                    continue;
                }
                if (fields.length != 2) throw new IllegalArgumentException("Invalid control command: " + line);
                try {
                    switch (fields[0]) {
                        case "CAPTURE" -> snapshot.capture();
                        case "RESTORE" -> snapshot.restore();
                        case "RELEASE" -> snapshot.release();
                        default -> throw new IllegalArgumentException("Unknown control command: " + fields[0]);
                    }
                    System.out.println("KCTF_CONTROL OK " + fields[0] + " " + fields[1]);
                } catch (Throwable failure) {
                    failure.printStackTrace(System.err);
                    System.out.println("KCTF_CONTROL ERROR " + fields[0] + " " + fields[1]);
                    System.out.flush();
                    break;
                }
                System.out.flush();
            }
        } finally {
            snapshot.close();
            application.close();
            QuarkusConfigFactory.setConfig(null);
            ConfigProviderResolver resolver = ConfigProviderResolver.instance();
            resolver.releaseConfig(resolver.getConfig());
            curated.close();
        }
    }

    /** Unlike a failed snapshot operation, a failed time command leaves the server usable and only fails the test. */
    private static void timeCommand(SnapshotControl control, String operation, String id, String argument) {
        try {
            if (operation.equals("TIME_OFFSET")) control.setTimeOffset(Integer.parseInt(argument));
            else control.runScheduledTask(new String(Base64.getDecoder().decode(argument), StandardCharsets.UTF_8));
            System.out.println("KCTF_CONTROL OK " + operation + " " + id);
        } catch (Throwable failure) {
            failure.printStackTrace(System.err);
            System.out.println("KCTF_CONTROL FAILED " + operation + " " + id + " "
                    + Base64.getEncoder().encodeToString(String.valueOf(failure.getMessage()).getBytes(StandardCharsets.UTF_8)));
        }
        System.out.flush();
    }

    private static final String GATE_PACKAGE = "io/github/wadahiro/keycloak/testframework/snapshot/timer";

    private static Path installRequestGateArchive(Path home, boolean includeTimerProvider) throws Exception {
        Path providers = home.resolve("providers");
        Files.createDirectories(providers);
        Path jarFile = providers.resolve("keycloak-test-request-gate.jar");
        // The gate and timer classes are shared with the embedded server: they come from the snapshot-timer artifact.
        var location = Path.of(Class.forName(GATE_PACKAGE.replace('/', '.') + ".RequestGate").getProtectionDomain().getCodeSource().getLocation().toURI());
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jarFile))) {
            if (Files.isDirectory(location)) {
                Path packageDirectory = location.resolve(GATE_PACKAGE);
                try (var files = Files.list(packageDirectory)) {
                    String includedClasses = includeTimerProvider ? "(GatedTimerFactory|RequestGate)" : "RequestGate";
                    for (Path file : files.filter(p -> p.getFileName().toString().matches(includedClasses + "(\\$.*)?\\.class")).toList()) {
                        addJarFile(output, location, file);
                    }
                }
            } else {
                try (JarFile source = new JarFile(location.toFile())) {
                    String includedClasses = includeTimerProvider ? "(GatedTimerFactory|RequestGate)" : "RequestGate";
                    for (JarEntry entry : source.stream().filter(e -> e.getName().matches(GATE_PACKAGE + "/" + includedClasses + "(\\$.*)?\\.class")).toList()) {
                        output.putNextEntry(new JarEntry(entry.getName()));
                        try (var input = source.getInputStream(entry)) { input.transferTo(output); }
                        output.closeEntry();
                    }
                }
            }
            if (includeTimerProvider) {
                output.putNextEntry(new JarEntry("META-INF/services/org.keycloak.timer.TimerProviderFactory"));
                output.write((GATE_PACKAGE.replace('/', '.') + ".GatedTimerFactory\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
                output.closeEntry();
            }
        }
        return jarFile;
    }

    private static void addJarFile(JarOutputStream output, Path root, Path file) throws Exception {
        String name = root.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "/");
        output.putNextEntry(new JarEntry(name));
        Files.copy(file, output);
        output.closeEntry();
    }

    /**
     * A Quarkus extension given by its two archives, runtime then deployment, rather than by coordinates: this JVM cannot
     * always resolve them (without the project's repositories Maven rejects even a cached artifact).
     */
    private static void addProviderClock(QuarkusBootstrap.Builder builder, String[] jars) {
        Path runtime = Path.of(jars[0]);
        builder.addAdditionalApplicationArchive(new AdditionalDependency(runtime, false, true));
        // The build step is found on the deployment class path, and uses classes of the runtime archive.
        builder.addAdditionalDeploymentArchive(runtime);
        builder.addAdditionalDeploymentArchive(Path.of(jars[1]));
    }

    private static ApplicationModel resolveApplicationModel() throws Exception {
        String version = System.getenv().getOrDefault("KCTF_KEYCLOAK_VERSION", "26.8.3");
        Path moduleDir = Files.createTempDirectory("kc-quarkus-test-runtime-");
        Path classesDir = Files.createDirectories(moduleDir.resolve("target/classes"));
        Path resourcesDir = Files.createDirectories(moduleDir.resolve("target/resources"));
        DependencyBuilder serverBuilder = DependencyBuilder.newInstance()
                .setGroupId("org.keycloak")
                .setArtifactId("keycloak-quarkus-server")
                .setVersion(version);
        try {
            serverBuilder.getClass().getMethod("addExclusion", String.class, String.class)
                    .invoke(serverBuilder, "org.jboss.logmanager", "log4j-jboss-logmanager");
        } catch (NoSuchMethodException oldQuarkusBootstrap) {
            // Quarkus 2.7 (used by Keycloak 19) does not expose dependency exclusions here.
        }
        Dependency server = serverBuilder.build();
        WorkspaceModule.Mutable module = WorkspaceModule.builder()
                .setModuleId(WorkspaceModuleId.of("io.github.wadahiro.keycloak.testframework", "keycloak-quarkus-test-runtime", version))
                .setModuleDir(moduleDir)
                .setBuildDir(moduleDir)
                .addArtifactSources(ArtifactSources.main(
                        SourceDir.of(moduleDir.resolve("src/main/java"), classesDir),
                        SourceDir.of(moduleDir.resolve("src/main/resources"), resourcesDir)))
                .addDependencyConstraint(Dependency.pomImport("org.keycloak", "keycloak-quarkus-parent", version))
                .addDependency(server)
                .addDependency(DependencyBuilder.newInstance().setGroupId("com.oracle.database.jdbc").setArtifactId("ojdbc17").setVersion("23.26.2.0.0").build())
                .addDependency(DependencyBuilder.newInstance().setGroupId("com.oracle.database.nls").setArtifactId("orai18n").setVersion("23.26.2.0.0").build());
        WorkspaceModule builtModule = module.build();
        MavenArtifactResolver resolver = MavenArtifactResolver.builder()
                .setWorkspaceDiscovery(true)
                .setOffline(false)
                .build();
        return new BootstrapAppModelResolver(resolver).resolveModel(builtModule);
    }

    /** Set by the parent when the server is to include the provider clock. */
    private static final String PROVIDER_CLOCK_JARS = "KCTF_PROVIDER_CLOCK_JARS";

    private static List<Path> installProviderDependencies(Path home) throws Exception {
        Path providers = home.resolve("providers");
        Files.createDirectories(providers);
        List<Path> installedProviders = new java.util.ArrayList<>();
        String coordinates = System.getenv().getOrDefault("KCTF_PROVIDER_DEPENDENCIES", "");
        if (!coordinates.isBlank()) {
            MavenArtifactResolver resolver = MavenArtifactResolver.builder().setWorkspaceDiscovery(true).setOffline(false).build();
            for (String coordinate : coordinates.split(";")) {
                if (coordinate.isBlank()) continue;
                String[] parts = coordinate.split(":", -1);
                if (parts.length != 3) throw new IllegalArgumentException("Invalid provider dependency coordinate: " + coordinate);
                var artifact = resolver.resolve(new DefaultArtifact(parts[0], parts[1], "", "jar", parts[2])).getArtifact();
                Path target = providers.resolve(parts[0] + "__" + parts[1] + ".jar");
                Files.copy(artifact.getFile().toPath(), target, StandardCopyOption.REPLACE_EXISTING);
                installedProviders.add(target);
            }
        }
        String localProviderClasses = System.getenv().getOrDefault("KCTF_LOCAL_PROVIDER_CLASSES", "");
        int localProviderIndex = 0;
        for (String classes : localProviderClasses.split(";")) {
            if (classes.isBlank()) continue;
            Path localProvider = providers.resolve("test-project-provider-" + localProviderIndex++ + ".jar");
            addDirectoryAsJar(Path.of(classes), localProvider);
            installedProviders.add(localProvider);
        }
        // Provider files from disk, as a distribution takes JARs in its providers directory; directories are packaged.
        String providerFiles = System.getenv().getOrDefault("KCTF_PROVIDER_FILES", "");
        int providerFileIndex = 0;
        for (String file : providerFiles.split(java.util.regex.Pattern.quote(java.io.File.pathSeparator))) {
            if (file.isBlank()) continue;
            Path source = Path.of(file);
            String name = source.getFileName().toString();
            Path target = providers.resolve("provider-file-" + providerFileIndex++ + "-" + (name.endsWith(".jar") ? name : name + ".jar"));
            if (Files.isDirectory(source)) addDirectoryAsJar(source, target);
            else Files.copy(source, target, StandardCopyOption.REPLACE_EXISTING);
            installedProviders.add(target);
        }
        return installedProviders;
    }

    private static void addDirectoryAsJar(Path classes, Path target) throws Exception {
        if (!Files.isDirectory(classes)) {
            throw new IllegalArgumentException("Current project provider classes do not exist: " + classes);
        }
        try (var paths = Files.walk(classes); var output = new ZipOutputStream(Files.newOutputStream(target))) {
            for (Path file : paths.filter(Files::isRegularFile).toList()) {
                String name = classes.relativize(file).toString().replace(file.getFileSystem().getSeparator(), "/");
                output.putNextEntry(new ZipEntry(name));
                Files.copy(file, output);
                output.closeEntry();
            }
        }
    }

    private static void setKeycloakHome(Path home) throws Exception {
        System.setProperty("kc.home.dir", home.toString());
        Class<?> environment = Class.forName("org.keycloak.quarkus.runtime.Environment");
        try {
            environment.getMethod("setHomeDir", Path.class).invoke(null, home);
        } catch (NoSuchMethodException oldKeycloak) {
            // Keycloak 20 reads kc.home.dir directly and has no setter yet.
        }
    }

    /**
     * Prepares Keycloak's CLI the way Keycloak's own test launcher (keycloak-junit5, {@code org.keycloak.Keycloak}) does for
     * each release: 26.8 runs the CLI once with a no-op build, 26.4 marks the configuration as built, and 26.0 only hands
     * the arguments over. Releases before 26 need the arguments too: they select default providers and apply the other
     * build-time options in the build step, which otherwise sees none of them.
     */
    private static void prepareCli(String version, String... args) throws Exception {
        String[] parts = version.split("[.]");
        int major = Integer.parseInt(parts[0]);
        int minor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
        if (major > 26 || (major == 26 && minor >= 8)) {
            if (!initSys26(args)) throw new IllegalStateException("Keycloak CLI did not prepare the start-dev runtime");
            return;
        }
        if (major == 26 && minor >= 4) System.setProperty("kc.config.built", "true");
        Class.forName("org.keycloak.quarkus.runtime.configuration.ConfigArgsConfigSource")
                .getMethod("setCliArgs", String[].class).invoke(null, (Object) args);
    }

    private static boolean initSys26(String... args) throws Exception {
        var sourceDirectory = Files.createTempDirectory("kc-noop-picocli-source-");
        var classesDirectory = Files.createTempDirectory("kc-noop-picocli-classes-");
        String source = "package io.github.wadahiro.keycloak.testframework.quarkus.generated;\n"
                + "public final class NoOpPicocli extends org.keycloak.quarkus.runtime.cli.Picocli {\n"
                + " public static int exitCode = Integer.MIN_VALUE;\n"
                + " @Override public void build() {}\n"
                + " @Override public void start() { throw new AssertionError(); }\n"
                + " @Override public void exit(int code) { exitCode = code; }\n"
                + "}\n";
        Path sourceFile = sourceDirectory.resolve("NoOpPicocli.java");
        Files.writeString(sourceFile, source);
        int result = ToolProvider.getSystemJavaCompiler().run(null, null, null, "-classpath",
                System.getProperty("java.class.path"), "-d", classesDirectory.toString(), sourceFile.toString());
        if (result != 0) throw new IllegalStateException("Unable to compile the Keycloak CLI bootstrap shim");
        try (URLClassLoader loader = new URLClassLoader(new java.net.URL[] {classesDirectory.toUri().toURL()}, QuarkusServer.class.getClassLoader())) {
            Class<?> shim = Class.forName("io.github.wadahiro.keycloak.testframework.quarkus.generated.NoOpPicocli", true, loader);
            Object picocli = shim.getConstructor().newInstance();
            shim.getMethod("parseAndRun", List.class).invoke(picocli, List.of(args));
            int exitCode = (int) shim.getField("exitCode").get(null);
            int rebuiltCode = Class.forName("org.keycloak.quarkus.runtime.cli.command.AbstractAutoBuildCommand")
                    .getField("REBUILT_EXIT_CODE").getInt(null);
            System.setProperty("kc.config.built", "true");
            return exitCode == rebuiltCode;
        }
    }
}
