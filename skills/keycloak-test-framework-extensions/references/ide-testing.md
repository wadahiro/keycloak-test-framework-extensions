# IDE test execution

Both IntelliJ IDEA and Eclipse can run integration tests through their ordinary JUnit launchers.
Import the SPI/provider and integration-test modules as separate Maven projects/modules. Run legacy SPI unit tests from the SPI module; run Framework tests from the integration-test module, which consumes the packaged SPI/provider artifact.
Do not place old-Keycloak SPI sources or tests that compile against old server APIs in the integration-test module: its test classpath includes the Framework dependency graph and may expose newer Keycloak classes to the IDE compiler.
Keep the extension in project test scope and configure one matching runtime artifact under `keycloak-test-runtime-maven-plugin` dependencies.
Run `process-test-classes` before direct JUnit launches to generate the descriptor; runtime libraries stay outside the test classpath.

Configure the IDE's JUnit process to use JDK 17 or later.
With an adapter, set `KEYCLOAK_JAVA_HOME` in the JUnit launch environment to the server JDK listed in [setup](setup.md), and configure exactly one runtime artifact per integration-test module.

Keep legacy Java 11 unit tests in their existing module and run configuration.
Do not add the modern Keycloak Test Framework or the extension to that module's test dependencies.
Use an IDE Maven launch with `verify` when Maven Failsafe lifecycle behavior is needed; direct JUnit runs do not invoke Maven lifecycle phases.
The POMs in [setup](setup.md) include the runtime plugin.
In IntelliJ IDEA, add a Maven `process-test-classes` goal under **Before launch**; in Eclipse, run it as a Maven Build launch first.
