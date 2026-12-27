package io.github.wadahiro.keycloak.testframework.browser;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * An OAuth/OIDC authorization response read from the browser URL after the redirect to the client. The Framework's
 * {@code oauth.parseLoginResponse()} reads the Selenium driver (or, on the injected OIDC client, that client's own
 * session); this works with any {@link BrowserSession}. Pass the code on to {@code oauth.doAccessTokenRequest(code)}, which is plain HTTP.
 */
public record AuthorizationResponse(Map<String, String> parameters) {

    public AuthorizationResponse {
        parameters = Map.copyOf(parameters);
    }

    /** Waits until the session URL starts with {@code redirectUri}, then parses it. */
    public static AuthorizationResponse await(BrowserSession session, String redirectUri) {
        return await(session, redirectUri, BrowserSession.DEFAULT_TIMEOUT);
    }

    public static AuthorizationResponse await(BrowserSession session, String redirectUri, Duration timeout) {
        session.waitForUrl(url -> url.startsWith(redirectUri), timeout);
        return parse(session.currentUrl());
    }

    /** Parses the query of {@code url}, or its fragment when the response travels there. */
    public static AuthorizationResponse parse(String url) {
        URI uri = URI.create(url);
        Map<String, String> query = pairs(uri.getRawQuery());
        if (!query.isEmpty()) return new AuthorizationResponse(query);
        return new AuthorizationResponse(pairs(uri.getRawFragment()));
    }

    private static Map<String, String> pairs(String raw) {
        Map<String, String> result = new LinkedHashMap<>();
        if (raw == null || raw.isEmpty()) return result;
        for (String pair : raw.split("&")) {
            if (pair.isEmpty()) continue;
            int eq = pair.indexOf('=');
            String key = decode(eq < 0 ? pair : pair.substring(0, eq));
            String value = eq < 0 ? "" : decode(pair.substring(eq + 1));
            result.putIfAbsent(key, value);
        }
        return result;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }

    public String code() { return parameters.get("code"); }

    public String state() { return parameters.get("state"); }

    public String error() { return parameters.get("error"); }

    public String errorDescription() { return parameters.get("error_description"); }

    public String sessionState() { return parameters.get("session_state"); }

    public String issuer() { return parameters.get("iss"); }

    /** True when the response carries a code and no error. */
    public boolean isSuccess() { return code() != null && error() == null; }
}
