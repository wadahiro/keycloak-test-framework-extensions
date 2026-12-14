package io.github.wadahiro.keycloak.testframework.diagnostics;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class RedactorTest {
    @Test
    void masksBearerTokensAndJwts() {
        String jwt = "eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1c2VyIn0.c2lnbmF0dXJlMTIz";
        assertFalse(Redactor.redact("Authorization: Bearer " + jwt).contains("eyJ"));
        assertFalse(Redactor.redact("token was " + jwt + " ok").contains("eyJ"));
        assertFalse(Redactor.redact("Bearer abcdefghijklmnop").contains("abcdefghij"));
    }

    @Test
    void masksKeyedValuesInEveryShape() {
        assertEquals("client_secret=***&x=1", Redactor.redact("client_secret=hunter2hunter2&x=1"));
        assertEquals("{\"password\":\"***\",\"a\":1}", Redactor.redact("{\"password\":\"s3cr3t\",\"a\":1}"));
        assertEquals("\\\"access_token\\\":\\\"***\\\"", Redactor.redact("\\\"access_token\\\":\\\"abc.def\\\""));
        assertEquals("password: ***", Redactor.redact("password: hunter2"));
        assertEquals("userPassword:: ***", Redactor.redact("userPassword:: e1NTSEF9c2VjcmV0"));
        assertEquals("userPassword: ***", Redactor.redact("userPassword: secret"));
        assertEquals("?code=***&state=ok", Redactor.redact("?code=abc123&state=ok"));
    }

    @Test
    void leavesOrdinaryTextAlone() {
        String line = "2026-12-14 INFO [org.keycloak.events] type=LOGIN, realmId=test, clientId=account, userId=u1";
        assertEquals(line, Redactor.redact(line));
        assertEquals("", Redactor.redact(""));
        assertNull(Redactor.redact(null));
    }

    @Test
    void secretFieldNames() {
        assertTrue(Redactor.secretKey("secret"));
        assertTrue(Redactor.secretKey("credentials"));
        assertTrue(Redactor.secretKey("registrationAccessToken"));
        assertFalse(Redactor.secretKey("clientId"));
    }
}
