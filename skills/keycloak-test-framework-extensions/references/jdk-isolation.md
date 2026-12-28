# Maven and JDK isolation

Determine three JDKs before changing anything: the production server's, the existing unit tests' and the integration-test runner's. Preserve the application's Java target and unit-test runtime.

## Recommended layout

- SPI/provider module: compile against the intended Keycloak SPI version and preserve its supported Java target and unit-test runtime.
- Extension artifacts: modern Java test tooling, included only as test dependencies by consumers.
- Integration-test module: modern Framework and JUnit, Failsafe tests on JDK 17 or later; consumes the built SPI/provider artifact and starts Keycloak on its required server JDK.

Keep the SPI implementation sources out of the Framework integration-test module. Framework dependencies can bring newer Keycloak classes onto that module's test compile classpath; this can cause IDE or Maven conflicts when tests in the same module compile directly against older server APIs. A plain JUnit test is affected by the same classpath if it imports those old APIs, even when it does not use Framework annotations.
If a legacy provider has tests that require its old Keycloak APIs, keep those tests in the SPI module and run them with its original dependency set. Use the integration-test module to test the packaged provider through Keycloak's public authentication flows.

The Maven launcher JVM, compiler JVM, test JVM, and Keycloak JVM can be different.
`maven.compiler.release=11` selects language/API/bytecode compatibility; it does not change the JVM running unit tests.

A Java 11 unit-test module pins both javac and Surefire to `unit.java.home`, a property you define (for example `${env.JAVA11_HOME}`):

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-compiler-plugin</artifactId>
  <configuration>
    <release>11</release>
    <fork>true</fork>
    <executable>${unit.java.home}/bin/javac</executable>
  </configuration>
</plugin>
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-surefire-plugin</artifactId>
  <configuration><jvm>${unit.java.home}/bin/java</jvm></configuration>
</plugin>
```

An existing project using Maven Toolchains can retain it instead.
Choose a compiler toolchain and a Surefire/Failsafe JVM explicitly; do not replace unrelated user-wide toolchain settings.
Keep Java 11's older JUnit version in that module; the modern Framework brings its own newer test dependencies to the integration module.

## Commands

Run Maven with `JAVA_HOME` set to the runner JDK (17 or later) and `KEYCLOAK_JAVA_HOME` set to the server JDK.
`mvn test` runs the unit tests; Failsafe starts Keycloak only at `verify`.
The integration module compiles its test sources during `test`, so run a whole-reactor build with the modern launcher.
To run only the existing unit tests, select their module: `mvn -pl <module> test`.

## CI

Install the server JDK first and save its path as `KEYCLOAK_JAVA_HOME`, then select the launcher JDK.
Set `JAVA11_HOME` separately when a Java 11 module needs its own compiler or test JVM.
Do not overwrite either saved path when switching `JAVA_HOME`.

## IntelliJ IDEA and Eclipse

Ordinary JUnit launches in IntelliJ IDEA and Eclipse use the integration-test module's Maven test classpath.
Set the JUnit launch JRE to JDK 17 or later and set `KEYCLOAK_JAVA_HOME` in that launch's environment to the selected Keycloak server JDK.
Run `keycloak-test-runtime:prepare` or the module lifecycle through `process-test-classes` before direct JUnit launches so the child classpath descriptor exists.
Keep the Java 11 module's test dependencies and JUnit launch separate.
See [IDE test execution](ide-testing.md) for detailed steps and troubleshooting.
