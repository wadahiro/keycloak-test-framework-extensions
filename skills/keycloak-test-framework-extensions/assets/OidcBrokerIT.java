// Put this in src/test/java/example/. It runs on the embedded server and through a runtime adapter.
package example;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.keycloak.representations.idm.IdentityProviderMapperRepresentation;
import org.keycloak.representations.userprofile.config.UPAttribute;
import org.keycloak.representations.userprofile.config.UPAttributePermissions;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.annotations.TestSetup;
import org.keycloak.testframework.realm.IdentityProviderBuilder;
import org.keycloak.testframework.realm.ManagedRealm;

import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.broker.BrokerIdentityLinks;
import io.github.wadahiro.keycloak.testframework.broker.InjectOidcTestIdentityProvider;
import io.github.wadahiro.keycloak.testframework.broker.OidcIdentity;
import io.github.wadahiro.keycloak.testframework.broker.OidcTestIdentityProvider;
import io.github.wadahiro.keycloak.testframework.browser.KeycloakLogin;

import jakarta.ws.rs.BadRequestException;
import jakarta.ws.rs.NotFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@KeycloakIntegrationTest
public class OidcBrokerIT {
    @InjectRealm
    ManagedRealm realm;

    @InjectOidcClient
    OidcClient app;

    @InjectOidcTestIdentityProvider
    OidcTestIdentityProvider idp;

    // Runs once for the class. Do not register realm.cleanup() here: it runs after every test method.
    @TestSetup
    public void installIdentityProvider() {
        declareUserAttribute("department");

        var builder = IdentityProviderBuilder.create().alias("partner").providerId("oidc").enabled(true);
        idp.keycloakConfig("broker-client", "broker-secret").forEach(builder::attribute);
        try (var response = realm.admin().identityProviders().create(builder.build())) {
            assertEquals(201, response.getStatus());
        }

        var mapper = new IdentityProviderMapperRepresentation();
        mapper.setName("department");
        mapper.setIdentityProviderAlias("partner");
        mapper.setIdentityProviderMapper("oidc-user-attribute-idp-mapper");
        mapper.setConfig(Map.of("syncMode", "INHERIT", "claim", "department", "user.attribute", "department"));
        try (var response = realm.admin().identityProviders().get("partner").addMapper(mapper)) {
            assertEquals(201, response.getStatus());
        }
    }

    // Keycloak 24 and later drop attributes that the user profile does not declare.
    private void declareUserAttribute(String name) {
        try {
            var profile = realm.admin().users().userProfile().getConfiguration();
            if (profile == null) return;   // Keycloak 15 has no user profile and keeps every attribute.
            profile.addOrReplaceAttribute(new UPAttribute(name,
                    new UPAttributePermissions(Set.of("admin"), Set.of("admin"))));
            realm.admin().users().userProfile().update(profile);
        } catch (NotFoundException | BadRequestException noUserProfile) {
            // Releases before 24 without the user profile feature keep every attribute.
        }
    }

    @Test
    void firstLoginCreatesALinkedUserWithTheMappedAttribute() {
        idp.nextLogin(OidcIdentity.subject("directory-42")
                .claim("preferred_username", "alice")
                .claim("email", "alice@example.test")
                .claim("email_verified", true)
                .claim("department", "engineering"));

        var flow = app.startLogin();
        KeycloakLogin.social(flow.browser(), "partner");
        // First broker login asks to review the profile, because the claims carry no names.
        KeycloakLogin.updateProfile(flow.browser(), "Alice", "Example", null);

        var authorization = flow.awaitAuthorizationResponse();
        assertTrue(authorization.redirected(), flow.browser().visibleText());

        var link = BrokerIdentityLinks.forRealm(realm).findByUsername("alice")
                .identityProvider("partner").orElseThrow();
        assertEquals("directory-42", link.externalUserId());
        var user = realm.admin().users().search("alice", true).get(0);
        assertEquals(List.of("engineering"),
                realm.admin().users().get(user.getId()).toRepresentation().getAttributes().get("department"));
    }

    @Test
    void aDeniedLoginCreatesNoUser() {
        int before = realm.admin().users().count();
        idp.denyNextLogin();

        var flow = app.startLogin();
        KeycloakLogin.social(flow.browser(), "partner");

        // Keycloak stays on its own page instead of redirecting to the application, so redirected() is false.
        assertFalse(flow.awaitAuthorizationResponse().redirected());
        assertEquals(before, realm.admin().users().count());
    }
}
