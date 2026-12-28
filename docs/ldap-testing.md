# LDAP federation tests

The `keycloak-test-framework-ldap` artifact provides a loopback LDAP server backed by UnboundID's in-memory directory implementation.
It is intended for tests of Keycloak's built-in LDAP User Federation provider and LDAP storage mappers.
It is not a replacement for interoperability tests against Active Directory or another production directory.

The LDAP server runs in the test JVM on a dynamic loopback port, and Keycloak connects to it over LDAP.
This needs Keycloak on the same host, embedded or in a managed child JVM; a remote or containerized Keycloak cannot reach the test JVM's loopback address.

The dependency, a complete test, the annotation attributes and the traps are in [the LDAP reference](../skills/keycloak-test-framework-extensions/references/ldap.md).
In this repository, [`LdapFederationIT`](../quarkus-integration-tests/src/test/java/io/github/wadahiro/keycloak/testframework/quarkus/LdapFederationIT.java) logs a federated user in through a real browser and checks a user-attribute mapper.

## Custom schema

UnboundID's standard schema is enforced, so mappers on your own attributes need your schema merged in before the server starts.
Existing OpenLDAP `.schema` and `cn=config` LDIF files can be used as they are, and every definition is parsed strictly so a mistake is not silently dropped.
Schema is fixed for the life of the server, and matching rules that UnboundID does not implement are only approximated.
Formats and limits are in [the reference](../skills/keycloak-test-framework-extensions/references/ldap.md#custom-schema).

## memberOf emulation

Directories such as OpenLDAP with the memberof overlay and Active Directory maintain `memberOf` on user entries from group membership.
The optional emulation follows the overlay, so Keycloak's group mapper and user search filters can be tested against it.
It is direct memberships only, without referential integrity, and recomputed by scanning the directory, which suits test-sized data.
See [the reference](../skills/keycloak-test-framework-extensions/references/ldap.md#memberof).
[`LdapSchemaMemberOfIT`](../quarkus-integration-tests/src/test/java/io/github/wadahiro/keycloak/testframework/quarkus/LdapSchemaMemberOfIT.java) combines a writable custom-attribute mapper, memberOf-based groups, and a `memberOf` user search filter.

## Coordinated state reset

The LDAP server takes part in snapshots so that directory entries, the federation configuration and imported users return to one baseline together.
The directory is restored before the database restore clears Keycloak's caches.
Only directory data is captured, not server configuration.

The helper uses plain LDAP with simple bind. Apart from the optional `memberOf` emulation, it does not emulate Active Directory behavior, TLS, StartTLS, or SASL.

See [snapshot lifecycle](snapshot.md) for snapshot setup and reset boundaries.
