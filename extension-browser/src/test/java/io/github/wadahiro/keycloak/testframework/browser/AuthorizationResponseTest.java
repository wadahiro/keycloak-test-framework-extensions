package io.github.wadahiro.keycloak.testframework.browser;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Duration;
import java.util.function.Predicate;

import org.junit.jupiter.api.Test;

class AuthorizationResponseTest {
    @Test
    void parsesQueryFragmentAndErrors() {
        AuthorizationResponse r = AuthorizationResponse.parse("http://h/cb?code=a%20b&state=s&session_state=x&iss=http%3A%2F%2Fi");
        assertTrue(r.isSuccess());
        assertEquals("a b", r.code());
        assertEquals("http://i", r.issuer());
        assertEquals("c", AuthorizationResponse.parse("http://h/cb#code=c&state=s").code());
        AuthorizationResponse err = AuthorizationResponse.parse("http://h/cb?error=access_denied&error_description=no+way");
        assertFalse(err.isSuccess());
        assertEquals("no way", err.errorDescription());
        assertNull(AuthorizationResponse.parse("http://h/cb").code());
    }

    @Test
    void awaitWaitsOnTheSessionThenParses() {
        BrowserSession session = new BrowserSession() {
            public void navigate(String url) {}
            public String currentUrl() { return "http://h/cb?code=abc"; }
            public void waitForUrl(Predicate<String> c, Duration t) { assertTrue(c.test("http://h/cb?code=abc")); assertFalse(c.test("http://other/")); }
            public void fill(String s, String v) {}
            @Override
            public String value(String s) { return ""; }
            public void click(String s) {}
            public String title() { return ""; }
            public String text(String s) { return ""; }
            public String visibleText() { return ""; }
            public boolean isVisible(String s) { return false; }
            public void waitForVisible(String s, Duration t) {}
            public void clearCookies() {}
            public byte[] screenshot() { return new byte[0]; }
            public String engine() { return "fake"; }
            public <T> T unwrap(Class<T> type) { throw new IllegalStateException(); }
        };
        assertEquals("abc", AuthorizationResponse.await(session, "http://h/cb").code());
    }
}
