# Isolated runtime Maven plugin

The extension JAR and version-specific runtime JAR contain no Keycloak server libraries.
Keycloak dependencies are resolved by `keycloak-test-runtime-maven-plugin` in Maven's isolated plugin class realm.
The plugin writes their absolute paths to `target/test-classes/META-INF/keycloak-test-runtime.properties`.
The Quarkus extension reads that descriptor and uses the official Quarkus bootstrap APIs to start Keycloak 19–26 in a separate JVM.
The Undertow adapter uses the same prepared classpath to start Keycloak 15.0.2 through its version-specific bootstrap.

After importing the extensions BOM and defining `keycloak-test-framework-extensions.version` as shown in [Getting started](getting-started.md), add the runtime Maven plugin to the build.
The plugin and its runtime artifact are not managed as project dependencies by the BOM, so use that same property for both versions.

```xml
<plugin>
    <groupId>io.github.wadahiro.keycloak.testframework</groupId>
    <artifactId>keycloak-test-runtime-maven-plugin</artifactId>
    <version>${keycloak-test-framework-extensions.version}</version>
    <executions>
        <execution>
            <id>prepare-keycloak-runtime</id>
            <phase>process-test-classes</phase>
            <goals>
                <goal>prepare</goal>
            </goals>
        </execution>
    </executions>
    <dependencies>
        <dependency>
            <groupId>io.github.wadahiro.keycloak.testframework</groupId>
            <artifactId>keycloak-test-runtime-quarkus26</artifactId>
            <version>${keycloak-test-framework-extensions.version}</version>
        </dependency>
    </dependencies>
</plugin>
```

Use `keycloak-test-runtime-quarkus<major>` with the Quarkus extension for Keycloak 19–26.
Do not add the runtime artifact to the project dependencies.
Its normal Maven dependencies are available to the plugin goal but stay outside the IDE and test-runner classpaths.

`mvn verify` runs the bound goal before Failsafe.
For a direct IDE JUnit launch, add a Maven `process-test-classes` Before launch task; this compiles test classes and generates the descriptor before JUnit starts.
A standalone `keycloak-test-runtime:prepare` Maven goal also generates the descriptor when invoked from the configured integration-test module.
Set the JUnit launch JRE independently from `KEYCLOAK_JAVA_HOME`, which selects the child server JDK.

Use one runtime artifact per integration-test module.
A missing descriptor fails with a message pointing to the Maven plugin setup.

## Limits of the Quarkus test server

- It is a single Keycloak server. Behaviour that needs two or more nodes, such as cluster-aware tasks running once across nodes or replicated caches, is not covered.
- It uses an in-memory H2 database (`db=dev-mem`) unless `option("db", ...)` says otherwise. [Snapshot reset](snapshot.md) works with H2 only.
- It is configured through `KeycloakServerConfig`. The adapter does not copy a `keycloak.conf` into the server home.

## Using another patch version

Each runtime artifact is tested with the latest Keycloak patch of its series, for example `keycloak-test-runtime-quarkus21-0` with 21.0.2.
To test against the exact patch you run in production, set `keycloakVersion` in the plugin configuration of your own `pom.xml`, so the choice is versioned in git with your project:

```xml
<plugin>
    <groupId>io.github.wadahiro.keycloak.testframework</groupId>
    <artifactId>keycloak-test-runtime-maven-plugin</artifactId>
    <version>${keycloak-test-framework-extensions.version}</version>
    <configuration>
        <keycloakVersion>21.0.1</keycloakVersion>
    </configuration>
    <!-- executions and the runtime dependency as above -->
</plugin>
```

The plugin then resolves Keycloak and Quarkus at that version, using Keycloak's own dependency management, so Quarkus matches that release.
The version must be a plain `major.minor.patch` and must belong to the same series as the runtime artifact; `26.6.0` is rejected by the 26.4 runtime.
The build logs a warning whenever the version differs from the tested one, and the Quarkus extension repeats it once when the server starts.

Only the tested patch version is verified by this project's CI. Other patch versions of a supported series are used at your own risk.
Pass `-Dkc.test.runtime.version=<version>` in CI to make the build fail if the selected version is not the one you expect.
To confirm which version a test run started, look for the `Starting Keycloak <version> on JDK <feature>` line the Quarkus extension logs, or assert on `adminClient.serverInfo().getInfo().getSystemInfo().getVersion()` in a test.
The goal must run in the `package` phase or later when the runtime artifact comes from the same reactor build.
