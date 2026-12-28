# Testing LDAP federation

`keycloak-test-framework-ldap` starts an UnboundID in-memory LDAP server in the test JVM.
Use it to test Keycloak's LDAP user federation and LDAP mappers. It does not replace tests against Active Directory or another production directory.

## Contents

- [Dependency](#dependency)
- [Example](#example)
- [API](#api)
- [Custom schema](#custom-schema)
- [memberOf](#memberof)
- [State reset](#state-reset)
- [Traps](#traps)

## Dependency

The BOM in [setup](setup.md) manages the version. Its POMs do not include this artifact, so add it:

```xml
<dependency>
    <groupId>io.github.wadahiro.keycloak.testframework</groupId>
    <artifactId>keycloak-test-framework-ldap</artifactId>
    <scope>test</scope>
</dependency>
```

## Example

```java
import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.ldap.InjectLdapTestServer;
import io.github.wadahiro.keycloak.testframework.ldap.LdapTestServer;
import org.junit.jupiter.api.Test;
import org.keycloak.common.util.MultivaluedHashMap;
import org.keycloak.representations.idm.ComponentRepresentation;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.annotations.TestSetup;
import org.keycloak.testframework.realm.ManagedRealm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@KeycloakIntegrationTest
public class LdapLoginIT {
    @InjectRealm
    ManagedRealm realm;

    @InjectLdapTestServer
    LdapTestServer ldap;

    @InjectOidcClient
    OidcClient app;

    @TestSetup
    public void configureFederation() throws Exception {
        ldap.directory().add("dn: dc=example,dc=test", "objectClass: top", "objectClass: domain", "dc: example");
        ldap.directory().add("dn: ou=people,dc=example,dc=test", "objectClass: organizationalUnit", "ou: people");
        ldap.directory().add("dn: uid=alice,ou=people,dc=example,dc=test", "objectClass: inetOrgPerson",
                "cn: Alice Example", "sn: Example", "uid: alice", "mail: alice@example.test",
                "userPassword: alice-password");

        var config = new MultivaluedHashMap<String, String>();
        config.putSingle("vendor", "other");
        config.putSingle("connectionUrl", ldap.getConnectionUrl());
        config.putSingle("usersDn", "ou=people,dc=example,dc=test");
        config.putSingle("bindDn", ldap.getBindDn());
        config.putSingle("bindCredential", ldap.getBindPassword());
        config.putSingle("authType", "simple");
        config.putSingle("usernameLDAPAttribute", "uid");
        config.putSingle("rdnLDAPAttribute", "uid");
        config.putSingle("uuidLDAPAttribute", "entryUUID");
        config.putSingle("userObjectClasses", "inetOrgPerson");
        config.putSingle("editMode", "READ_ONLY");
        config.putSingle("importEnabled", "true");
        config.putSingle("syncRegistrations", "false");
        config.putSingle("searchScope", "1");
        config.putSingle("pagination", "false");

        var storage = new ComponentRepresentation();
        storage.setName("ldap");
        storage.setProviderId("ldap");
        storage.setProviderType("org.keycloak.storage.UserStorageProvider");
        storage.setParentId(realm.admin().toRepresentation().getId());
        storage.setConfig(config);
        try (var response = realm.admin().components().add(storage)) {
            assertEquals(201, response.getStatus());
        }
    }

    @Test
    void ldapUserLogsIn() {
        var flow = app.startLogin();
        flow.login("alice", "alice-password");
        var authorization = flow.awaitAuthorizationResponse();
        assertTrue(authorization.redirected());
        assertTrue(app.doAccessTokenRequest(authorization.code()).isSuccess());
    }
}
```

A mapper is a component too: provider type `org.keycloak.storage.ldap.mappers.LDAPStorageMapper`, parent id the storage component's id (`ApiUtil.getCreatedId(response)`, `org.keycloak.testframework.util`).
For example, `user-attribute-ldap-mapper` takes `ldap.attribute`, `user.model.attribute`, `read.only` and `always.read.value.from.ldap`.

## API

| Annotation attribute | Default |
| --- | --- |
| `lifecycle` | `CLASS` |
| `baseDn` | `dc=example,dc=test` |
| `bindDn` | `cn=admin,dc=example,dc=test` |
| `bindPassword` | `test-password` |
| `schema` | `{}` (standard schema) |
| `memberOf` | `false` |
| `memberOfMembershipAttributes` | `{"member"}` |

`LdapTestServer` offers `getConnectionUrl()`, `getBaseDn()`, `getBindDn()`, `getBindPassword()`, `synchronizeMemberOf()` and `directory()`, the UnboundID `InMemoryDirectoryServer`, for seeding, reading and changing entries.
Classes that ask for different settings get separate servers.

## Custom schema

The server enforces its schema: an attribute that no object class of the entry allows is rejected.
`schema = "ldap/x-example.schema"` merges your definitions into the standard schema at start.
A value is a classpath resource, or a file path prefixed with `file:`.

| Extension | Content |
| --- | --- |
| `.schema` | OpenLDAP `slapd.conf` syntax: `attributetype`, `objectclass`, `objectidentifier`, `ldapsyntax`, `ditcontentrule`, `#` comments, indented continuation lines |
| `.ldif` | A subschema entry (`attributeTypes`, `objectClasses`) or OpenLDAP `cn=config` entries (`olcAttributeTypes`, `olcObjectClasses`, `olcObjectIdentifier`) |

```text
# 1.3.6.1.4.1.32473 is the example enterprise number reserved for documentation (RFC 5612).
objectidentifier xExampleRoot 1.3.6.1.4.1.32473.1

attributetype ( xExampleRoot:1.1
    NAME 'x-example-badgeNumber'
    EQUALITY caseIgnoreMatch
    SYNTAX 1.3.6.1.4.1.1466.115.121.1.15{64}
    SINGLE-VALUE )

objectclass ( xExampleRoot:2.1
    NAME 'x-example-person'
    SUP top AUXILIARY
    MAY x-example-badgeNumber )
```

Add `objectClass: x-example-person` to seeded users, and set `userObjectClasses` to `inetOrgPerson, x-example-person` so users that Keycloak creates get it too.
Writing back to the directory needs `editMode` `WRITABLE` and `read.only` `false` on the mapper.

In LDIF, plain entries and `changetype: modify` records are read and `{N}` ordering prefixes removed. OID macros are expanded in the OID position and in `SYNTAX`, including the `name:suffix` form.
Definitions are parsed strictly; a bad file fails the test with its name. `include` and other directives are rejected, so inline them.
Matching rules that UnboundID does not implement fall back to another comparison. The schema cannot change after start.
A later file overrides a definition with the same OID; do not reuse a standard attribute name under another OID.
`LdapSchemaLoader.load(classLoader, locations...)` parses the same files outside the annotation.

## memberOf

`memberOf = true` keeps an operational `memberOf` on entries, listing the groups whose `member` values name them, like the OpenLDAP overlay.
Set `memberOfMembershipAttributes = {"member", "uniqueMember"}` to follow other attributes.

- LDAP clients, including Keycloak, see it updated after adds, modifies, deletes, renames and transactions; a renamed or deleted group is reflected too.
- Writes through `ldap.directory()` bypass the server's listener. It is recomputed before the next client search or compare and at snapshot capture; call `ldap.synchronizeMemberOf()` before reading it through that handle.
- It is `USAGE dSAOperation` and `NO-USER-MODIFICATION`: returned only when requested by name or with `+`, works in search filters, and client writes fail with `constraintViolation`.
- Only direct memberships count. Renaming or deleting a member does not update the group's values; values that are not DNs or name no entry are ignored, as is the `#'...'B` suffix of `uniqueMember`.
- Each client search scans the directory, so keep the data small.
- A `memberOf` definition in your own schema replaces the built-in one; keep it operational, or searches fail.

For Keycloak's `group-ldap-mapper`, set `user.roles.retrieve.strategy` to `GET_GROUPS_FROM_USER_MEMBEROF_ATTRIBUTE` and `memberof.ldap.attribute` to `memberOf`.
Group joins in `LDAP_ONLY` mode write `member` on the group, which updates the user's `memberOf`.
A `customUserSearchFilter` such as `(memberOf=cn=developers,ou=groups,dc=example,dc=test)` federates only a group's members.

## State reset

With `@ResetKeycloakState` or an `@InjectSnapshot` field, the directory is captured and restored together with the database: after `@TestSetup`, and again after each test, LDAP first.
`snapshot.capture()` replaces both baselines. Without snapshots, directory changes stay until the server is closed.
Snapshots need CLASS fixtures and no parallel execution, see [snapshot](snapshot.md). Only directory data is restored, not server settings.

## Traps

- The server starts empty: add the base DN entry yourself.
- It listens on a `127.0.0.1` port, so Keycloak (embedded or a child JVM) must run on the same host.
- Plain LDAP with simple bind only: no TLS, StartTLS or SASL, and no Active Directory behavior apart from the `memberOf` emulation.
