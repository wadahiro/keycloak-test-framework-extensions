package io.github.wadahiro.keycloak.testframework.clock.deployment;

import java.io.File;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Set;
import io.github.wadahiro.keycloak.testframework.clock.ClockCallRewriter;
import io.github.wadahiro.keycloak.testframework.clock.ProviderClockScan;
import io.quarkus.deployment.annotations.BuildProducer;
import io.quarkus.deployment.annotations.BuildStep;
import io.quarkus.deployment.builditem.BytecodeTransformerBuildItem;
import io.quarkus.deployment.pkg.builditem.CurateOutcomeBuildItem;
import io.quarkus.maven.dependency.ResolvedDependency;

/**
 * Runs in Keycloak's Quarkus build, which the embedded server and the Quarkus adapter both do at each start: the
 * provider archives of the test get their system clock reads redirected, in memory.
 */
public class ProviderClockProcessor {
    /** Where the Quarkus adapter names the provider archives it adds to the build; unset on the embedded server. */
    static final String ARCHIVES = "kctf.provider-clock.archives";

    @BuildStep
    void redirectClockReads(CurateOutcomeBuildItem curateOutcome, BuildProducer<BytecodeTransformerBuildItem> transformers) {
        if (!ProviderClockScan.enabled()) return;
        Set<String> classes = new LinkedHashSet<>();
        for (String archive : System.getProperty(ARCHIVES, "").split(File.pathSeparator)) {
            if (!archive.isBlank()) classes.addAll(ProviderClockScan.classes(Path.of(archive)));
        }
        // The embedded server adds the test's providers as direct dependencies of the application it builds.
        for (ResolvedDependency dependency : curateOutcome.getApplicationModel().getDependencies()) {
            if (!dependency.isDirect() || !dependency.isRuntimeCp() || !ofTheTest(dependency)) continue;
            for (Path path : dependency.getResolvedPaths()) classes.addAll(ProviderClockScan.classes(path));
        }
        for (String name : classes) {
            transformers.produce(new BytecodeTransformerBuildItem(name.replace('/', '.'),
                    (className, visitor) -> new ClockCallRewriter(visitor)));
        }
    }

    /** Keycloak, the Framework and this project's timer also register providers, and stay on the real clock. */
    static boolean ofTheTest(ResolvedDependency dependency) {
        String group = dependency.getGroupId(), artifact = dependency.getArtifactId();
        if (group.equals("org.keycloak") && artifact.startsWith("keycloak-")) return false;
        if (group.equals("org.keycloak.testframework")) return false;
        return !(group.equals("io.github.wadahiro.keycloak.testframework") && artifact.startsWith("keycloak-test-framework-"));
    }
}
