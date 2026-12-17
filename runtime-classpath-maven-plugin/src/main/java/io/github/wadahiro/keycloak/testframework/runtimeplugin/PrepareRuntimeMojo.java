package io.github.wadahiro.keycloak.testframework.runtimeplugin;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.jar.JarFile;
import org.apache.maven.model.Dependency;
import org.apache.maven.model.Plugin;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecutionException;
import org.apache.maven.plugins.annotations.Component;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.eclipse.aether.RepositorySystem;
import org.eclipse.aether.RepositorySystemSession;
import org.eclipse.aether.artifact.Artifact;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.collection.CollectRequest;
import org.eclipse.aether.graph.DependencyNode;
import org.eclipse.aether.repository.RemoteRepository;
import org.eclipse.aether.resolution.ArtifactDescriptorRequest;
import org.eclipse.aether.resolution.ArtifactRequest;
import org.eclipse.aether.resolution.ArtifactResult;
import org.eclipse.aether.resolution.DependencyRequest;

/** Writes a test-classpath descriptor from the selected runtime dependency graph. */
@Mojo(name = "prepare", threadSafe = true)
public final class PrepareRuntimeMojo extends AbstractMojo {
    private static final String DESCRIPTOR = "META-INF/keycloak-test-runtime.properties";
    private static final String PLUGIN_ARTIFACT_ID = "keycloak-test-runtime-maven-plugin";

    @Component
    private RepositorySystem repositorySystem;

    @Parameter(defaultValue = "${repositorySystemSession}", readonly = true, required = true)
    private RepositorySystemSession repositorySession;

    @Parameter(defaultValue = "${project.remoteProjectRepositories}", readonly = true, required = true)
    private List<RemoteRepository> remoteRepositories;

    @Parameter(defaultValue = "${project.build.plugins}", readonly = true, required = true)
    private List<Plugin> buildPlugins;

    @Parameter(defaultValue = "${project.build.testOutputDirectory}", required = true)
    private File testOutputDirectory;

    @Parameter(property = "kc.test.runtime.version")
    private String requestedVersion;

    /**
     * Optional patch version of the runtime's Keycloak series, for example {@code 21.0.1} with the 21.0 runtime.
     * Keycloak and Quarkus are then resolved at that version. It is not bound to a command-line property so the
     * chosen version lives in the project's POM. Versions outside the runtime's series are rejected.
     */
    @Parameter
    private String keycloakVersion;

    @Override
    public void execute() throws MojoExecutionException {
        try {
            Dependency runtimeDependency = runtimeDependency();
            Artifact rootArtifact = new DefaultArtifact(runtimeDependency.getGroupId(), runtimeDependency.getArtifactId(),
                    runtimeDependency.getClassifier(), "jar", runtimeDependency.getVersion());
            CollectRequest collectRequest = new CollectRequest();
            collectRequest.setRoot(new org.eclipse.aether.graph.Dependency(rootArtifact, "runtime"));
            collectRequest.setRepositories(remoteRepositories);
            if (keycloakVersion != null) applyVersionOverride(collectRequest, rootArtifact);
            DependencyNode root = repositorySystem.collectDependencies(repositorySession, collectRequest).getRoot();
            List<ArtifactResult> resolved = repositorySystem.resolveDependencies(repositorySession, new DependencyRequest(root, null)).getArtifactResults();

            List<File> jars = new ArrayList<>();
            Properties runtime = null;
            File runtimeJar = null;
            for (ArtifactResult result : resolved) {
                Artifact artifact = result.getArtifact();
                File file = artifact.getFile();
                if (file == null || !file.isFile() || !file.getName().endsWith(".jar")) continue;
                File canonical = file.getCanonicalFile();
                if (!jars.contains(canonical)) jars.add(canonical);
                Properties candidate = readDescriptor(canonical);
                if (candidate != null) {
                    if (runtime != null) throw new MojoExecutionException("Configure exactly one Keycloak runtime artifact as a dependency of keycloak-test-runtime-maven-plugin.");
                    runtime = candidate;
                    runtimeJar = canonical;
                }
            }
            if (runtime == null) {
                throw new MojoExecutionException("The configured runtime dependency has no " + DESCRIPTOR + " metadata.");
            }
            String effectiveVersion = keycloakVersion != null ? keycloakVersion : runtime.getProperty("version");
            if (requestedVersion != null && !requestedVersion.equals(effectiveVersion)) {
                throw new MojoExecutionException("Configured runtime " + effectiveVersion + " does not match kc.test.runtime.version=" + requestedVersion + ". Select the matching plugin dependency.");
            }
            jars.remove(runtimeJar);
            jars.add(0, runtimeJar);
            Properties prepared = new Properties();
            prepared.putAll(runtime);
            if (keycloakVersion != null) {
                prepared.setProperty("testedVersion", runtime.getProperty("version"));
                prepared.setProperty("version", keycloakVersion);
            }
            prepared.setProperty("classpath", String.join(File.pathSeparator, jars.stream().map(File::getPath).toList()));
            File output = new File(testOutputDirectory, DESCRIPTOR);
            Files.createDirectories(output.toPath().getParent());
            try (FileOutputStream stream = new FileOutputStream(output)) {
                prepared.store(stream, "Generated by keycloak-test-runtime:prepare; do not edit");
            }
            getLog().info("Prepared Keycloak " + effectiveVersion + " runtime classpath in " + output);
        } catch (MojoExecutionException e) {
            throw e;
        } catch (Exception e) {
            throw new MojoExecutionException("Could not prepare the isolated Keycloak runtime classpath", e);
        }
    }

    /**
     * Resolves the runtime at {@link #keycloakVersion} instead of the version its POM pins. Keycloak's own
     * dependency management is applied so Quarkus and its libraries match that release, which the runtime POM's
     * pinned versions would otherwise override.
     */
    private void applyVersionOverride(CollectRequest collectRequest, Artifact runtimeArtifact) throws Exception {
        String tested = readDescriptor(resolveJar(runtimeArtifact)).getProperty("version");
        try {
            VersionOverride.validate(keycloakVersion, tested);
        } catch (IllegalArgumentException e) {
            throw new MojoExecutionException(e.getMessage());
        }
        String quarkusVersion = VersionOverride.quarkusVersion(Files.readString(resolve(
                new DefaultArtifact("org.keycloak", "keycloak-parent", "pom", keycloakVersion)).toPath()));
        if (quarkusVersion == null) {
            throw new MojoExecutionException("keycloak-parent " + keycloakVersion + " declares no quarkus.version");
        }
        collectRequest.setManagedDependencies(repositorySystem.readArtifactDescriptor(repositorySession,
                new ArtifactDescriptorRequest(new DefaultArtifact("org.keycloak", "keycloak-quarkus-parent", "pom", keycloakVersion),
                        remoteRepositories, null)).getManagedDependencies());
        collectRequest.addDependency(new org.eclipse.aether.graph.Dependency(
                new DefaultArtifact("org.keycloak", "keycloak-quarkus-server", "jar", keycloakVersion), "runtime"));
        for (String id : List.of("quarkus-bootstrap-maven-resolver", "quarkus-bootstrap-app-model", "quarkus-bootstrap-core", "quarkus-test-common")) {
            collectRequest.addDependency(new org.eclipse.aether.graph.Dependency(
                    new DefaultArtifact("io.quarkus", id, "jar", quarkusVersion), "runtime"));
        }
        if (VersionOverride.differsFromTested(keycloakVersion, tested)) {
            getLog().warn("Using Keycloak " + keycloakVersion + " with Quarkus " + quarkusVersion + " instead of the tested Keycloak " + tested
                    + ". Other patch versions of a supported series are unverified and used at your own risk.");
        }
    }

    private File resolve(Artifact artifact) throws Exception {
        return repositorySystem.resolveArtifact(repositorySession, new ArtifactRequest(artifact, remoteRepositories, null))
                .getArtifact().getFile();
    }

    private File resolveJar(Artifact runtimeArtifact) throws Exception {
        File file = resolve(runtimeArtifact);
        if (!file.isFile() || !file.getName().endsWith(".jar")) {
            throw new MojoExecutionException("The runtime artifact " + runtimeArtifact + " resolved to " + file
                    + ", not a jar; run the build through the package phase when overriding keycloakVersion.");
        }
        return file;
    }

    private Dependency runtimeDependency() throws MojoExecutionException {
        List<Dependency> matches = new ArrayList<>();
        for (Plugin plugin : buildPlugins) {
            if (!PLUGIN_ARTIFACT_ID.equals(plugin.getArtifactId())) continue;
            for (Dependency dependency : plugin.getDependencies()) {
                if (dependency.getArtifactId() != null && dependency.getArtifactId().startsWith("keycloak-test-runtime-")) {
                    matches.add(dependency);
                }
            }
        }
        if (matches.size() != 1) {
            throw new MojoExecutionException("Configure exactly one keycloak-test-runtime-* artifact as a dependency of keycloak-test-runtime-maven-plugin.");
        }
        Dependency dependency = matches.get(0);
        if (dependency.getVersion() == null || dependency.getVersion().contains("${")) {
            throw new MojoExecutionException("The runtime plugin dependency version must be resolved by Maven before prepare runs.");
        }
        return dependency;
    }

    private Properties readDescriptor(File jar) throws IOException {
        try (JarFile archive = new JarFile(jar)) {
            var entry = archive.getJarEntry(DESCRIPTOR);
            if (entry == null) return null;
            Properties properties = new Properties();
            try (var stream = archive.getInputStream(entry)) {
                properties.load(stream);
            }
            return properties;
        }
    }
}
