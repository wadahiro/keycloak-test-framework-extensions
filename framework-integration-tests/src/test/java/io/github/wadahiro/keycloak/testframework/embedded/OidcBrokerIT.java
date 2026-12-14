package io.github.wadahiro.keycloak.testframework.embedded;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.annotations.TestSetup;
import org.keycloak.testframework.realm.IdentityProviderBuilder;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.representations.idm.IdentityProviderMapperRepresentation;

import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;
import io.github.wadahiro.keycloak.testframework.browser.KeycloakLogin;
import io.github.wadahiro.keycloak.testframework.broker.BrokerIdentityLinks;
import io.github.wadahiro.keycloak.testframework.broker.InjectOidcTestIdentityProvider;
import io.github.wadahiro.keycloak.testframework.broker.OidcIdentity;
import io.github.wadahiro.keycloak.testframework.broker.OidcTestIdentityProvider;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@KeycloakIntegrationTest
public class OidcBrokerIT {
    private static final String IDP_ALIAS = "test-oidc-idp";
    private static final String LOCAL_USERNAME = "brokered-oidc-user";
    private static final String REMOTE_SUBJECT = "directory-oidc-42";

    @InjectRealm
    ManagedRealm realm;

    @InjectOidcClient
    OidcClient app;

    @InjectOidcTestIdentityProvider
    OidcTestIdentityProvider identityProvider;

    @TestSetup
    public void installIdentityProvider() {
        var builder = IdentityProviderBuilder.create().alias(IDP_ALIAS).providerId("oidc").enabled(true);
        identityProvider.keycloakConfig("test-broker-client", "test-broker-secret")
                .forEach(builder::attribute);
        try (var response = realm.admin().identityProviders().create(builder.build())) {
            assertEquals(201, response.getStatus(), "Failed to install the test OIDC broker IdP: "
                    + response.readEntity(String.class));
        }
        realm.cleanup().add(adminRealm -> adminRealm.identityProviders().get(IDP_ALIAS).remove());

        IdentityProviderMapperRepresentation mapper = new IdentityProviderMapperRepresentation();
        mapper.setName("department-claim-to-user-attribute");
        mapper.setIdentityProviderAlias(IDP_ALIAS);
        mapper.setIdentityProviderMapper("oidc-user-attribute-idp-mapper");
        mapper.setConfig(Map.of("syncMode", "IMPORT", "claim", "department", "user.attribute", "firstName"));
        try (var response = realm.admin().identityProviders().get(IDP_ALIAS).addMapper(mapper)) {
            assertEquals(201, response.getStatus(), "Failed to add the department claim mapper");
        }
    }

    @Test
    void brokeredOidcLoginMapsIdentityAndCreatesFederatedLink() {
        identityProvider.nextLogin(OidcIdentity.subject(REMOTE_SUBJECT)
                .claim("preferred_username", LOCAL_USERNAME)
                .claim("email", "brokered-oidc@example.test")
                .claim("email_verified", true)
                .claim("department", "engineering"));

        var flow = app.startLogin();
        flow.browser().waitForVisible("#social-" + IDP_ALIAS, java.time.Duration.ofSeconds(10));
        KeycloakLogin.social(flow.browser(), IDP_ALIAS);
        completeProfileReviewIfRequired(flow.browser());
        completeProfileRequiredActionIfPresent(flow.browser());

        var authorization = flow.awaitAuthorizationResponse();
        assertTrue(authorization.redirected(), "Current URL: " + flow.browser().currentUrl() + "\n"
                + flow.browser().visibleText());
        var tokens = app.doAccessTokenRequest(authorization.code());
        assertTrue(tokens.isSuccess(), tokens.getErrorDescription());
        var userInfo = app.doUserInfoRequest(tokens.getAccessToken());
        assertTrue(userInfo.isSuccess());
        assertEquals(LOCAL_USERNAME, userInfo.getUserInfo().getPreferredUsername());
        assertEquals("brokered-oidc@example.test", userInfo.getUserInfo().getEmail());

        var linkedUser = BrokerIdentityLinks.forRealm(realm).findByUsername(LOCAL_USERNAME);
        var link = linkedUser.identityProvider(IDP_ALIAS).orElseThrow();
        assertEquals(REMOTE_SUBJECT, link.externalUserId());
        assertEquals(LOCAL_USERNAME, link.externalUsername());
        var user = realm.admin().users().search(LOCAL_USERNAME).get(0);
        assertEquals("engineering", user.getFirstName());
    }

    private void completeProfileReviewIfRequired(BrowserSession browser) {
        browser.waitForVisible("[name=lastName]", BrowserSession.DEFAULT_TIMEOUT);
        assertEquals("engineering", browser.value("[name=firstName]"),
                "The department claim mapper should set the local first name before profile review");
        KeycloakLogin.updateProfile(browser, null, "OIDC", null);
    }

    private void completeProfileRequiredActionIfPresent(BrowserSession browser) {
        if (browser.currentUrl().contains("execution=VERIFY_PROFILE")) {
            assertEquals("engineering", browser.value("[name=firstName]"),
                    "The department claim mapper should set the local first name before required actions run");
            KeycloakLogin.updateProfile(browser, null, "OIDC", "brokered-oidc@example.test");
        }
    }
}
