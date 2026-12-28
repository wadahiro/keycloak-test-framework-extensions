#!/usr/bin/env bash
# Runs the projects under consumer-tests/ the way a user would get the extensions: published to a Maven repository,
# resolved by their published POMs, outside this build. The reactor's integration tests cannot see a broken published
# POM or jar, because they resolve the modules from their source POMs.
#
#   JAVA_HOME           JDK 25 (Maven and the Framework)
#   CONSUMER_JAVA_HOME  JDK of the consumer projects, JAVA_HOME by default
#   JDK11_HOME          JDK 11 (publishing build and the Keycloak 15 server)
#   consumer-test.sh [embedded|quarkus|undertow15|skill-embedded|skill-quarkus|skill-undertow15]...   (all by default)
# The skill-* projects are the POMs and the tests under skills/*/assets, so that what the skill tells users to copy works.
set -euo pipefail
root=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
: "${JAVA_HOME:?set JAVA_HOME to JDK 25}" "${JDK11_HOME:?set JDK11_HOME to JDK 11}"
projects=("$@")
[ ${#projects[@]} -gt 0 ] || projects=(embedded quarkus undertow15 skill-embedded skill-quarkus skill-undertow15)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
source_repo=${MAVEN_REPO_LOCAL:-$HOME/.m2/repository}
keycloak=$(sed -n 's:.*<tested.keycloak.version>\(.*\)</tested.keycloak.version>.*:\1:p' "$root/pom.xml" | head -1)
version=$(sed -n '/<parent>/,/<\/parent>/!s:^    <version>\(.*\)</version>.*:\1:p' "$root/pom.xml" | head -1)

echo "== Publishing $version to a temporary repository"
(cd "$root" && JAVA11_HOME="$JDK11_HOME" KEYCLOAK_JAVA_HOME="$JDK11_HOME" mvn -B -q -Ppublishing,all-runtimes \
  -Dmaven.repo.local="$source_repo" -DaltDeploymentRepository="mvn-repo::file://$work/published" clean deploy -DskipTests)

# A copy of the local repository without this project's artifacts, so that they can only come from the published one.
mkdir -p "$work/consumer-repo"
cp -R "$source_repo/." "$work/consumer-repo/"
rm -rf "$work/consumer-repo/io/github/wadahiro/keycloak/testframework"
for project in "${projects[@]}"; do
  echo "== Consumer project: $project"
  consumer_jdk=${CONSUMER_JAVA_HOME:-$JAVA_HOME}
  server_jdk=$consumer_jdk
  extra=()
  pom="consumer-tests/$project/pom.xml"
  if [[ $project == skill-* ]]; then
    assets="$root/skills/keycloak-test-framework-extensions/assets"
    pom="$work/$project/pom.xml"
    mkdir -p "$work/$project/src/test/java/example"
    cp "$assets"/*.java "$work/$project/src/test/java/example/"
    kind=adapter
    [ "$project" != skill-embedded ] || kind=embedded
    # The published build under test is a snapshot, which the asset (made for releases) does not look for.
    # Written into the POM, as a user does it: the Quarkus server's own JVM reads the POM again, without -D properties.
    sed -e 's:<snapshots><enabled>false</enabled></snapshots>::' -e "s:SET_A_RELEASE:$version:" \
      -e "s^https://raw.githubusercontent.com/wadahiro/keycloak-test-framework-extensions/mvn-repo^file://$work/published^" \
      "$assets/pom-$kind.xml" >"$pom"
    case $project in
      skill-quarkus) extra+=("-Dkeycloak-test-runtime.artifact=keycloak-test-runtime-quarkus26") ;;
      skill-undertow15)
        server_jdk=$JDK11_HOME
        extra+=("-Dkeycloak-test-adapter.artifact=keycloak-test-framework-undertow"
          "-Dkeycloak-test-runtime.artifact=keycloak-test-runtime-undertow15") ;;
    esac
  fi
  if [ "$project" = undertow15 ]; then
    server_jdk=$JDK11_HOME
    # A provider built for Keycloak 15, which cannot be a source of a project that also has Keycloak 26 on its classpath.
    (cd "$root" && JAVA11_HOME="$JDK11_HOME" KEYCLOAK_JAVA_HOME="$JDK11_HOME" mvn -B -q -Pundertow15 -pl undertow-spi-fixture -am \
      -Dmaven.repo.local="$source_repo" compile)
    extra+=("-Dconsumer.provider.classes=$root/undertow-spi-fixture/target/classes")
  fi
  # A relative -f from another directory, on purpose: a server's own JVM then cannot find the project, nor its
  # <repositories>, so it must not need them to get what the extensions add to it.
  (cd "$root" && JAVA_HOME="$consumer_jdk" KEYCLOAK_JAVA_HOME="$server_jdk" mvn -B -f "$pom" -Dmaven.repo.local="$work/consumer-repo" \
    -Dextensions.repository="file://$work/published" -Dextensions.version="$version" -Dkeycloak.version="$keycloak" \
    ${extra[@]+"${extra[@]}"} clean verify)
done
echo "PASS: consumer projects ${projects[*]}"
