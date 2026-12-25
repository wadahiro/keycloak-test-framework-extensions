package io.github.wadahiro.keycloak.testframework.quarkus;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.lang.reflect.Field;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;
import jakarta.ws.rs.NotAuthorizedException;
import jakarta.ws.rs.ProcessingException;
import jakarta.ws.rs.core.Response;

import io.github.wadahiro.keycloak.testframework.providers.ProviderFiles;
import io.github.wadahiro.keycloak.testframework.time.ServerTimeBackend;
import org.keycloak.OAuth2Constants;
import org.keycloak.admin.client.Keycloak;
import org.keycloak.admin.client.KeycloakBuilder;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.representations.idm.RoleRepresentation;
import org.keycloak.representations.idm.UserRepresentation;
import org.keycloak.testframework.config.Config;
import org.keycloak.testframework.server.KeycloakServer;
import org.keycloak.testframework.server.KeycloakServerConfigBuilder;

/** Process-managed Quarkus Keycloak runtime bootstrapped from Maven-resolved artifacts. */
public final class QuarkusProcessServer implements KeycloakServer, ServerTimeBackend {
    private Process process;
    private BufferedWriter input;
    private Thread outputReader;
    private Thread shutdownHook;
    private final BlockingQueue<String> replies = new LinkedBlockingQueue<>();
    private String baseUrl;
    private Path runDirectory;

    @Override
    public synchronized void start(KeycloakServerConfigBuilder builder, boolean tlsEnabled) {
        if (process != null) throw new IllegalStateException("Quarkus process has already been started");
        try {
            Path javaHome = configuredJavaHome();
            RuntimeDescriptor runtime = RuntimeDescriptor.select(null);
            String keycloakVersion = runtime.version();
            warnOnce(runtime.untestedVersionWarning());
            int serverJava = requiredJava(runtime);
            verifyServerJava(javaHome, serverJava, keycloakVersion);
            System.getLogger(QuarkusProcessServer.class.getName()).log(System.Logger.Level.INFO,
                    "Starting Keycloak " + keycloakVersion + " on JDK " + serverJava);
            // The official Keycloak test framework builds callback URLs with its standard ports
            // (8080/8443). Keep Keycloak 19 on those ports so browser based broker and SAML
            // flows return to the server the framework started.
            boolean legacyPorts = keycloakVersion.startsWith("19.");
            int httpPort = legacyPorts ? 8080 : reservePort();
            int httpsPort = tlsEnabled ? (legacyPorts ? 8443 : reservePort()) : httpPort;
            int port = tlsEnabled ? httpsPort : httpPort;
            if (builder == null) throw new IllegalArgumentException("A KeycloakServerConfigBuilder is required");
            setDefaultOption(builder, "db", "dev-mem");
            setDefaultOption(builder, "hostname-strict", "false");
            setDefaultOption(builder, "http-enabled", "true");
            int quarkusMajor = Integer.parseInt(keycloakVersion.split("[.]", 2)[0]);
            if (quarkusMajor == 19) {
                if (hasOption(builder, "proxy") || hasOption(builder, "proxy-headers")) {
                    setDefaultOption(builder, "hostname-strict-https", "false");
                } else {
                    setDefaultOption(builder, "hostname-url", (tlsEnabled ? "https://localhost:8443" : "http://localhost:8080"));
                }
            }
            // Keycloak 26.8's CLI accepts the timer provider as an option; the CLI of earlier 26.x releases rejects it
            // as unknown, so those read it from the environment of the child process instead.
            boolean timerProviderByEnvironment = false;
            if (quarkusMajor >= 26) {
                if (timerProviderIsCliOption(keycloakVersion)) setDefaultOption(builder, "spi-timer--provider", "snapshot-barrier");
                else timerProviderByEnvironment = true;
            }
            mapProxyHeaders(builder, quarkusMajor);
            builder.option("http-port", Integer.toString(httpPort));
            if (tlsEnabled) builder.option("https-port", Integer.toString(httpsPort));
            List<String> keycloakArgs = keycloakArgs(builder, keycloakVersion);
            ProviderSetup providers = providerSetup(builder);
            baseUrl = (tlsEnabled ? "https" : "http") + "://localhost:" + port;
            runDirectory = Path.of(Config.get("kc.test.server.extension.quarkus.work", Path.of(System.getProperty("java.io.tmpdir"),
                    "keycloak-quarkus-runs").toString(), String.class));
            Files.createDirectories(runDirectory);
            runDirectory = Files.createTempDirectory(runDirectory, "quarkus-");
            String runtimeClasspath = runtime.classpath();
            verifyRuntimeClasspath(runtimeClasspath);
            var command = new java.util.ArrayList<String>(List.of(javaHome.resolve("bin").resolve(javaExecutable()).toString(),
                    "-Djava.util.logging.manager=org.jboss.logmanager.LogManager",
                    "--add-opens=java.base/java.lang.invoke=ALL-UNNAMED", "-XX:+EnableDynamicAgentLoading",
                    "-cp", runtimeClasspath, "io.github.wadahiro.keycloak.testframework.quarkus.QuarkusServer"));
            if (providers.providerClock()) {
                // Read by the provider clock's build step, so it goes before the main class.
                command.add(command.indexOf("-cp"), "-D" + PROVIDER_CLOCK_PACKAGES + "="
                        + System.getProperty(PROVIDER_CLOCK_PACKAGES, ""));
            }
            command.addAll(keycloakArgs);
            ProcessBuilder builderProcess = new ProcessBuilder(command).redirectErrorStream(true);
            // SPI options use "--" between SPI, provider and key from Keycloak 26.3; earlier releases have a single "-".
            if (timerProviderByEnvironment) builderProcess.environment().put(
                    atLeast(keycloakVersion, 26, 3) ? "KC_SPI_TIMER__PROVIDER" : "KC_SPI_TIMER_PROVIDER", "snapshot-barrier");
            builderProcess.environment().put("KC_PORT", Integer.toString(port));
            builderProcess.environment().put("KCTF_HTTP_TEST_PORT", Integer.toString(httpPort));
            builderProcess.environment().put("KCTF_HTTPS_TEST_PORT", Integer.toString(httpsPort));
            builderProcess.environment().put("KCTF_PROVIDER_DEPENDENCIES", String.join(";", providers.coordinates()));
            builderProcess.environment().put("KCTF_LOCAL_PROVIDER_CLASSES", String.join(";", providers.localProviderClasses()));
            builderProcess.environment().put("KCTF_PROVIDER_FILES", String.join(File.pathSeparator, providers.files()));
            if (providers.providerClock()) {
                builderProcess.environment().put("KCTF_PROVIDER_CLOCK_JARS", providerClockJars());
            }
            builderProcess.environment().put("KCTF_SCHEME", tlsEnabled ? "https" : "http");
            builderProcess.environment().put("KCTF_KEYCLOAK_VERSION", keycloakVersion);
            builderProcess.environment().put("KCTF_HOME_DIR", runDirectory.resolve("home").toString());
            if (quarkusMajor < 26) {
                builderProcess.environment().put("KEYCLOAK_ADMIN", Config.getAdminUsername());
                builderProcess.environment().put("KEYCLOAK_ADMIN_PASSWORD", Config.getAdminPassword());
            }
            process = builderProcess.start();
            input = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
            CompletableFuture<Void> ready = new CompletableFuture<>();
            outputReader = Thread.ofPlatform().daemon().name("quarkus-bootstrap-output").start(() -> readOutput(ready, port));
            shutdownHook = new Thread(this::stop, "quarkus-bootstrap-shutdown");
            Runtime.getRuntime().addShutdownHook(shutdownHook);
            ready.get(180, TimeUnit.SECONDS);
            assertReady();
            if (Integer.parseInt(keycloakVersion.split("[.]", 2)[0]) < 26) bootstrapFrameworkAdminClient(tlsEnabled);
        } catch (Exception e) {
            stop();
            throw new IllegalStateException("Unable to start the Quarkus Keycloak process; logs: " + runDirectory
                    + serverLogTail(), e);
        }
    }

    /** The last lines of the server output, so a start that failed on CI says why without the run directory. */
    private String serverLogTail() {
        try {
            List<String> lines = Files.readAllLines(runDirectory.resolve("server.log"), StandardCharsets.UTF_8);
            return "\n--- last lines of server.log ---\n"
                    + String.join("\n", lines.subList(Math.max(0, lines.size() - 40), lines.size()));
        } catch (IOException | RuntimeException e) {
            return "";
        }
    }

    @SuppressWarnings("unchecked")
    static List<String> keycloakArgs(KeycloakServerConfigBuilder builder, String keycloakVersion) throws Exception {
        var method = KeycloakServerConfigBuilder.class.getDeclaredMethod("toArgs");
        method.setAccessible(true);
        // Provider files travel as reserved options; they are installed into providers/, not passed to Keycloak.
        List<String> args = ((List<String>) method.invoke(builder)).stream()
                .filter(arg -> !arg.startsWith("--" + ProviderFiles.OPTION_PREFIX)).toList();
        if (!atLeast(keycloakVersion, 26, 3)) args = args.stream().map(QuarkusProcessServer::singleDashSpiOption).toList();
        // The shutdown options exist in Keycloak 26.8; they are absent from 26.0.8 and 26.4.7. The temporary admin
        // bootstrap options exist from 26.0.
        if (atLeast(keycloakVersion, 26, 8)) return args;
        boolean temporaryAdmin = atLeast(keycloakVersion, 26, 0);
        return args.stream().filter(arg -> (temporaryAdmin || (!arg.startsWith("--bootstrap-admin-client-id=")
                && !arg.startsWith("--bootstrap-admin-client-secret=")
                && !arg.startsWith("--bootstrap-admin-username=")
                && !arg.startsWith("--bootstrap-admin-password=")))
                && !arg.startsWith("--shutdown-delay=") && !arg.startsWith("--shutdown-timeout=")).toList();
    }

    /**
     * The Framework's {@code spiOption} writes {@code spi-<spi>--<provider>--<key>}, which Keycloak reads from 26.3. Older
     * releases read {@code spi-<spi>-<provider>-<key>} and ignore the other form. Only the option name is rewritten.
     */
    private static String singleDashSpiOption(String arg) {
        if (!arg.startsWith("--spi-")) return arg;
        int end = arg.indexOf('=');
        if (end < 0) end = arg.length();
        return "--" + arg.substring(2, end).replace("--", "-") + arg.substring(end);
    }

    /**
     * Keycloak 24 introduced {@code proxy-headers}; Keycloak 20–23 only accept {@code proxy}, whose {@code edge} mode
     * trusts the forwarded headers on a plain HTTP listener. The test configuration can therefore always use
     * {@code proxy-headers}, which is translated for the older releases unless {@code proxy} is set explicitly.
     */
    @SuppressWarnings("unchecked")
    static void mapProxyHeaders(KeycloakServerConfigBuilder builder, int keycloakMajor) throws Exception {
        if (keycloakMajor >= 24) return;
        Field optionsField = KeycloakServerConfigBuilder.class.getDeclaredField("options");
        optionsField.setAccessible(true);
        Map<String, String> options = (Map<String, String>) optionsField.get(builder);
        String proxyHeaders = options.remove("proxy-headers");
        if (proxyHeaders == null) return;
        if (!proxyHeaders.equals("xforwarded") && !proxyHeaders.equals("forwarded")) {
            throw new IllegalArgumentException("Unsupported proxy-headers value: " + proxyHeaders);
        }
        options.putIfAbsent("proxy", "edge");
    }

    @SuppressWarnings("unchecked")
    private static void setDefaultOption(KeycloakServerConfigBuilder builder, String key, String value) throws Exception {
        Field optionsField = KeycloakServerConfigBuilder.class.getDeclaredField("options");
        optionsField.setAccessible(true);
        Map<String, String> options = (Map<String, String>) optionsField.get(builder);
        if (!options.containsKey(key)) builder.option(key, value);
    }

    @SuppressWarnings("unchecked")
    private static boolean hasOption(KeycloakServerConfigBuilder builder, String key) throws Exception {
        Field optionsField = KeycloakServerConfigBuilder.class.getDeclaredField("options");
        optionsField.setAccessible(true);
        Map<String, String> options = (Map<String, String>) optionsField.get(builder);
        return options.containsKey(key);
    }

    @SuppressWarnings("unchecked")
    static ProviderSetup providerSetup(KeycloakServerConfigBuilder builder) throws Exception {
        var dependenciesMethod = KeycloakServerConfigBuilder.class.getDeclaredMethod("toDependencies");
        dependenciesMethod.setAccessible(true);
        var dependencies = (Iterable<Object>) dependenciesMethod.invoke(builder);
        var updater = Class.forName("org.keycloak.testframework.util.MavenProjectUtil")
                .getMethod("updateDependencyDetails", Class.forName("org.keycloak.testframework.server.KeycloakDependency"));
        Class<?> projectUtil = Class.forName("org.keycloak.testframework.util.MavenProjectUtil");
        List<String> coordinates = new java.util.ArrayList<>();
        List<String> localProviderClasses = new java.util.ArrayList<>();
        boolean providerClock = false;
        for (Object dependency : dependencies) {
            boolean currentProject = (boolean) dependency.getClass().getMethod("dependencyCurrentProject").invoke(dependency);
            Object updated = updater.invoke(null, dependency);
            String groupId = (String) updated.getClass().getMethod("getGroupId").invoke(updated);
            String artifactId = (String) updated.getClass().getMethod("getArtifactId").invoke(updated);
            String version = (String) updated.getClass().getMethod("getVersion").invoke(updated);
            if (groupId == null || artifactId == null || version == null || version.isBlank()) {
                throw new IllegalArgumentException("Unable to resolve Keycloak provider dependency: " + dependency);
            }
            if (artifactId.equals("keycloak-test-framework-provider-clock")) {
                // A Quarkus extension, so it joins the application the server builds instead of providers/.
                providerClock = true;
                continue;
            }
            if (currentProject) {
                Object module = projectUtil.getMethod("getCurrentModule").invoke(null);
                Object classesDir = module.getClass().getMethod("getClassesDir").invoke(module);
                localProviderClasses.add(classesDir.toString());
            } else {
                try {
                    Object module = projectUtil.getMethod("findLocalModule", String.class, String.class).invoke(null, groupId, artifactId);
                    Object classesDir = module.getClass().getMethod("getClassesDir").invoke(module);
                    localProviderClasses.add(classesDir.toString());
                } catch (java.lang.reflect.InvocationTargetException notLocal) {
                    coordinates.add(groupId + ":" + artifactId + ":" + version);
                }
            }
        }
        List<String> files = new java.util.ArrayList<>();
        for (ProviderFiles.ProviderFile file : ProviderFiles.of(builder)) {
            if (file.kind() == ProviderFiles.Kind.EAR) {
                throw new IllegalArgumentException("EAR provider archives are supported only by the Keycloak 15 (WildFly-based) runtime;"
                        + " pass the JAR files instead: " + file.path());
            }
            files.add(file.path().toString());
        }
        return new ProviderSetup(coordinates, localProviderClasses, files, providerClock);
    }

    /**
     * The provider clock's two archives, taken from this JVM's classpath. The server's JVM does not resolve them itself:
     * it cannot always find the project, and without its {@code <repositories>} Maven rejects even a cached artifact.
     */
    static String providerClockJars() {
        return classpathRoot("io/github/wadahiro/keycloak/testframework/clock/ShiftedClock.class") + File.pathSeparator
                + classpathRoot("io/github/wadahiro/keycloak/testframework/clock/deployment/ProviderClockProcessor.class");
    }

    /** The JAR or class directory on the classpath that holds a class file. */
    private static Path classpathRoot(String classFile) {
        var url = QuarkusProcessServer.class.getClassLoader().getResource(classFile);
        if (url == null) throw new IllegalStateException("Not on the test classpath: " + classFile);
        try {
            if (url.openConnection() instanceof java.net.JarURLConnection jar) return Path.of(jar.getJarFileURL().toURI());
            Path root = Path.of(url.toURI());
            for (int i = classFile.split("/").length; i > 0; i--) root = root.getParent();
            return root;
        } catch (java.io.IOException | java.net.URISyntaxException e) {
            throw new IllegalStateException("Cannot locate " + classFile + " in " + url, e);
        }
    }

    private static final String PROVIDER_CLOCK_PACKAGES = "kctf.provider-clock.packages";

    record ProviderSetup(List<String> coordinates, List<String> localProviderClasses, List<String> files,
            boolean providerClock) { }

    private void readOutput(CompletableFuture<Void> ready, int port) {
        Path log = runDirectory.resolve("server.log");
        System.setProperty("kctf.server.log.file", log.toAbsolutePath().toString()); // read by the diagnostics extension
        try (var reader = process.inputReader(StandardCharsets.UTF_8);
                var writer = Files.newBufferedWriter(log, StandardCharsets.UTF_8)) {
            for (String line; (line = reader.readLine()) != null;) {
                writer.write(line);
                writer.newLine();
                writer.flush();
                if (line.startsWith("KCTF_SERVER_STARTED port=" + port)) ready.complete(null);
                if (!ready.isDone() && (line.startsWith("ERROR: Failed to start server") || line.startsWith("Exception in thread"))) {
                    ready.completeExceptionally(new IOException("Quarkus failed before readiness; logs: " + log));
                }
                if (line.startsWith("KCTF_CONTROL ")) replies.add(line);
            }
            if (!ready.isDone()) ready.completeExceptionally(new IOException("Quarkus exited before readiness; logs: " + log));
        } catch (IOException e) {
            ready.completeExceptionally(e);
        }
    }

    private void assertReady() throws Exception {
        HttpClient.Builder builder = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5));
        if (baseUrl.startsWith("https:")) builder.sslContext(trustAllContext());
        try (HttpClient client = builder.build()) {
            var response = client.send(HttpRequest.newBuilder(URI.create(baseUrl + "/realms/master"))
                    .timeout(Duration.ofSeconds(10)).GET().build(), HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() != 200) throw new IOException("Keycloak readiness returned " + response.statusCode());
        }
    }

    private static SSLContext trustAllContext() throws Exception {
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, new TrustManager[] {new X509TrustManager() {
            @Override public java.security.cert.X509Certificate[] getAcceptedIssuers() { return new java.security.cert.X509Certificate[0]; }
            @Override public void checkClientTrusted(java.security.cert.X509Certificate[] chain, String authType) { }
            @Override public void checkServerTrusted(java.security.cert.X509Certificate[] chain, String authType) { }
        }}, new java.security.SecureRandom());
        return context;
    }

    private void bootstrapFrameworkAdminClient(boolean tlsEnabled) throws Exception {
        var builder = KeycloakBuilder.builder().serverUrl(baseUrl).realm("master").clientId("admin-cli")
                .username(Config.getAdminUsername()).password(Config.getAdminPassword()).grantType(OAuth2Constants.PASSWORD);
        if (tlsEnabled) builder.resteasyClient(Keycloak.getClientProvider().newRestEasyClient(null, trustAllContext(), false));
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (true) {
            try (Keycloak admin = builder.build()) {
                var master = admin.realm("master");
                ClientRepresentation client = new ClientRepresentation();
                client.setClientId(Config.getAdminClientId());
                client.setEnabled(true);
                client.setProtocol("openid-connect");
                client.setPublicClient(false);
                client.setServiceAccountsEnabled(true);
                client.setSecret(Config.getAdminClientSecret());
                try (Response response = master.clients().create(client)) {
                    if (response.getStatus() != Response.Status.CREATED.getStatusCode()) {
                        throw new IOException("Unable to bootstrap Test Framework admin client: HTTP " + response.getStatus());
                    }
                }
                String clientId = master.clients().findByClientId(Config.getAdminClientId()).get(0).getId();
                UserRepresentation serviceAccount = master.clients().get(clientId).getServiceAccountUser();
                RoleRepresentation adminRole = master.roles().get("admin").toRepresentation();
                master.users().get(serviceAccount.getId()).roles().realmLevel().add(List.of(adminRole));
                return;
            } catch (ProcessingException e) {
                if (!hasCause(e, NotAuthorizedException.class) || System.nanoTime() >= deadline) throw e;
                Thread.sleep(100);
            }
        }
    }

    private static boolean hasCause(Throwable error, Class<? extends Throwable> type) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (type.isInstance(cause)) return true;
        }
        return false;
    }

    private Path configuredJavaHome() {
        String configured = Config.get("kc.test.server.extension.quarkus.java.home", System.getenv("KEYCLOAK_JAVA_HOME"), String.class);
        if (configured == null || configured.isBlank()) {
            throw new IllegalArgumentException("Set KEYCLOAK_JAVA_HOME or kc.test.server.extension.quarkus.java.home to JDK 25");
        }
        return Path.of(configured);
    }

    private void verifyServerJava(Path javaHome, int requiredJava, String keycloakVersion) throws IOException {
        Properties properties = new Properties();
        try (var reader = Files.newBufferedReader(javaHome.resolve("release"))) {
            properties.load(reader);
        }
        if (!properties.getProperty("JAVA_VERSION", "").replace("\"", "").startsWith(requiredJava + ".")) {
            throw new IllegalArgumentException("Keycloak " + keycloakVersion + " Quarkus runtime requires JDK " + requiredJava + ": " + javaHome);
        }
    }

    private static boolean timerProviderIsCliOption(String keycloakVersion) {
        return atLeast(keycloakVersion, 26, 8);
    }

    static boolean atLeast(String keycloakVersion, int major, int minor) {
        String[] parts = keycloakVersion.split("[.]");
        int actualMajor = Integer.parseInt(parts[0]);
        int actualMinor = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
        return actualMajor > major || (actualMajor == major && actualMinor >= minor);
    }

    /** The JDK is declared by the selected runtime artifact: Keycloak 26.0 and 26.4 run on 21, 26.8 on 25. */
    private static final java.util.concurrent.atomic.AtomicBoolean UNTESTED_VERSION_WARNED = new java.util.concurrent.atomic.AtomicBoolean();

    private static void warnOnce(String warning) {
        if (warning != null && UNTESTED_VERSION_WARNED.compareAndSet(false, true)) {
            System.getLogger(QuarkusProcessServer.class.getName()).log(System.Logger.Level.WARNING, warning);
        }
    }

    private int requiredJava(RuntimeDescriptor runtime) {
        int major = Integer.parseInt(runtime.version().split("[.]", 2)[0]);
        if (major < 19) {
            throw new IllegalArgumentException("Quarkus bootstrap does not support Keycloak " + runtime.version()
                    + "; Keycloak 15 is not a Quarkus distribution");
        }
        return runtime.javaFeature();
    }

    private static void verifyRuntimeClasspath(String classpath) {
        if (classpath == null || classpath.isBlank()) {
            throw new IllegalStateException("The prepared Quarkus runtime classpath is empty. Run keycloak-test-runtime:prepare.");
        }
        for (String entry : classpath.split(java.util.regex.Pattern.quote(File.pathSeparator))) {
            if (!Files.isRegularFile(Path.of(entry))) {
                throw new IllegalStateException("Prepared Quarkus runtime dependency is missing: " + entry
                        + ". Rerun keycloak-test-runtime:prepare.");
            }
        }
    }

    synchronized void command(String operation, String lease) {
        if (!isRunning()) throw new IllegalStateException("Quarkus server is not running; logs: " + runDirectory);
        try {
            input.write(operation + " " + lease);
            input.newLine();
            input.flush();
            String response = replies.poll(30, TimeUnit.SECONDS);
            if (response == null) throw new IOException("Timed out waiting for " + operation + " response");
            if (!response.equals("KCTF_CONTROL OK " + operation + " " + lease)) {
                throw new IOException("Quarkus runtime rejected " + operation + ": " + response);
            }
        } catch (Exception failure) {
            stop();
            throw new IllegalStateException("Quarkus snapshot command failed; logs: " + runDirectory, failure);
        }
    }

    @Override public void setTimeOffset(int seconds) { timeCommand("TIME_OFFSET", Integer.toString(seconds)); }

    @Override public void runScheduledTask(String name) {
        timeCommand("RUN_TASK", Base64.getEncoder().encodeToString(name.getBytes(StandardCharsets.UTF_8)));
    }

    /** A rejected time command is reported to the test; only a broken control channel stops the server. */
    private synchronized void timeCommand(String operation, String argument) {
        if (!isRunning()) throw new IllegalStateException("Quarkus server is not running; logs: " + runDirectory);
        String id = UUID.randomUUID().toString();
        String response;
        try {
            input.write(operation + " " + id + " " + argument);
            input.newLine();
            input.flush();
            response = replies.poll(30, TimeUnit.SECONDS);
            if (response == null) throw new IOException("Timed out waiting for " + operation + " response");
        } catch (Exception failure) {
            stop();
            throw new IllegalStateException("Quarkus time command failed; logs: " + runDirectory, failure);
        }
        if (response.equals("KCTF_CONTROL OK " + operation + " " + id)) return;
        String prefix = "KCTF_CONTROL FAILED " + operation + " " + id + " ";
        String reason = response.startsWith(prefix)
                ? new String(Base64.getDecoder().decode(response.substring(prefix.length())), StandardCharsets.UTF_8) : response;
        throw new IllegalStateException("Quarkus rejected " + operation + ": " + reason + "; logs: " + runDirectory);
    }

    private String javaExecutable() { return System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java"; }

    private int reservePort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    @Override
    public String getBaseUrl() { return baseUrl; }

    @Override
    public String getManagementBaseUrl() { return baseUrl; }

    public long getPid() {
        if (process == null) throw new IllegalStateException("Quarkus server has not started");
        return process.pid();
    }

    public synchronized boolean isRunning() { return process != null && process.isAlive(); }

    @Override
    public synchronized void stop() {
        try {
            if (input != null) {
                input.write("STOP");
                input.newLine();
                input.flush();
                input.close();
                input = null;
            }
            if (process != null && process.isAlive() && !process.waitFor(15, TimeUnit.SECONDS)) {
                process.destroy();
                if (!process.waitFor(5, TimeUnit.SECONDS)) process.destroyForcibly();
            }
            if (outputReader != null && outputReader != Thread.currentThread()) outputReader.join(5000);
        } catch (Exception e) {
            if (process != null) process.destroyForcibly();
        } finally {
            if (shutdownHook != null && Thread.currentThread() != shutdownHook) {
                try { Runtime.getRuntime().removeShutdownHook(shutdownHook); } catch (IllegalStateException ignored) { }
                shutdownHook = null;
            }
        }
    }
}
