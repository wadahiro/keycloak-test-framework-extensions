package io.github.wadahiro.keycloak.testframework.auth;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AuthorizationResponseUrlTest {
    @Test
    void aCodeOrAnErrorEndsTheLogin() {
        assertTrue(OidcClient.isAuthorizationResponse("http://app/callback?code=abc"));
        assertTrue(OidcClient.isAuthorizationResponse("http://app/callback?state=1&code=abc"));
        assertTrue(OidcClient.isAuthorizationResponse("http://app/callback#code=abc"));
        assertTrue(OidcClient.isAuthorizationResponse("http://app/callback?error=access_denied"));
    }

    @Test
    void keycloaksOwnPagesDoNotEndTheLogin() {
        assertFalse(OidcClient.isAuthorizationResponse(
                "http://kc/realms/r/login-actions/authenticate?session_code=x&execution=y"));
    }
}
