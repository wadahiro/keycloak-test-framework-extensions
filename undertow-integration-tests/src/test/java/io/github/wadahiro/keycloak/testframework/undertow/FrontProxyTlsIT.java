package io.github.wadahiro.keycloak.testframework.undertow;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.LinkedHashMap;
import java.util.Map;

import org.apache.http.impl.client.HttpClients;
import org.junit.jupiter.api.Test;
import org.keycloak.jose.jws.JWSInput;
import org.keycloak.representations.AccessToken;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.InjectUser;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.ManagedUser;

import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;
import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;
import io.github.wadahiro.keycloak.testframework.proxy.ClientCertificate;
import io.github.wadahiro.keycloak.testframework.proxy.FrontProxy;
import io.github.wadahiro.keycloak.testframework.proxy.InjectFrontProxy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

@KeycloakIntegrationTest(config = FrontProxyIT.ForwardedHeadersServerConfig.class)
class FrontProxyTlsIT {
    private static final String SUBJECT_HEADER = "X-Client-Cert-Subject";
    private static final String CERTIFICATE_HEADER = "X-Client-Cert";

    @InjectRealm
    ManagedRealm realm;

    @InjectUser(config = FrontProxyIT.ProxyUser.class)
    ManagedUser user;

    @InjectFrontProxy(ref = "tls", tls = true)
    FrontProxy proxy;

    @InjectFrontProxy(ref = "mtls", tls = true, clientAuth = FrontProxy.ClientAuth.WANT,
            clientCertificateSubjectHeader = SUBJECT_HEADER, clientCertificateHeader = CERTIFICATE_HEADER)
    FrontProxy mtls;

    @InjectFrontProxy(ref = "mtls-required", tls = true, clientAuth = FrontProxy.ClientAuth.NEED,
            clientCertificateSubjectHeader = SUBJECT_HEADER)
    FrontProxy requiredMtls;

    @InjectOidcClient
    OidcClient oauth;

    @InjectPlaywright
    ManagedPlaywright pw;

    @Test
    void keycloakBuildsHttpsUrlsForTheProxy() throws Exception {
        try (var client = HttpClient.newBuilder().sslContext(proxy.sslContext()).build()) {
            assertEquals(proxy.getBaseUrl() + "/", providerView(client, proxy, SUBJECT_HEADER).get("base-uri"));
        }
        assertTrue(proxy.getBaseUrl().startsWith("https://127.0.0.1:"), proxy.getBaseUrl());
    }

    @Test
    void browserLoginFromAPublicAddressCompletesOverHttps() throws Exception {
        // Over HTTPS the realm's default "SSL required: external requests" accepts a public client address.
        proxy.clientAddress("203.0.113.10");
        oauth.baseUrl(proxy.getBaseUrl());
        try (var backChannel = HttpClients.custom().setSSLContext(proxy.sslContext()).build()) {
            oauth.httpClient().set(backChannel);

            var flow = oauth.startLogin();
            var browser = flow.browser();
            browser.waitForVisible("#username", BrowserSession.DEFAULT_TIMEOUT);
            assertTrue(browser.currentUrl().startsWith(proxy.getRealmUrl(realm.getName()) + "/"), browser.currentUrl());
            flow.login(user.getUsername(), user.getPassword());

            var authorization = flow.awaitAuthorizationResponse();
            assertTrue(authorization.redirected(), "Current URL: " + browser.currentUrl() + "\n" + browser.visibleText());
            var tokens = oauth.doAccessTokenRequest(authorization.code());
            assertTrue(tokens.isSuccess(), tokens.getErrorDescription());
            AccessToken token = new JWSInput(tokens.getAccessToken()).readJsonContent(AccessToken.class);
            assertEquals(proxy.getRealmUrl(realm.getName()), token.getIssuer());

            browser.navigate(proxy.getRealmUrl(realm.getName()) + "/custom-test-spi/request");
            assertTrue(browser.visibleText().contains("remote-address=203.0.113.10"), browser.visibleText());
        } finally {
            oauth.httpClient().reset();
        }
    }

    @Test
    void presentedClientCertificateIsForwardedToTheProvider() throws Exception {
        var certificate = ClientCertificate.generate("CN=alice,O=Example");
        try (var client = HttpClient.newBuilder().sslContext(mtls.sslContext(certificate)).build()) {
            assertEquals("CN=alice,O=Example", providerView(client, mtls, SUBJECT_HEADER).get("header"));
            assertTrue(providerView(client, mtls, CERTIFICATE_HEADER).get("header").startsWith("-----BEGIN%20CERTIFICATE-----%0A"));
        }
    }

    @Test
    void certificateHeadersCannotBeSuppliedByTheClient() throws Exception {
        try (var anonymous = HttpClient.newBuilder().sslContext(mtls.sslContext()).build()) {
            var request = HttpRequest.newBuilder(URI.create(mtls.getRealmUrl(realm.getName())
                    + "/custom-test-spi/request?header=" + SUBJECT_HEADER)).header(SUBJECT_HEADER, "CN=forged").GET().build();
            assertTrue(anonymous.send(request, HttpResponse.BodyHandlers.ofString()).body().contains("header=\n"));

            // A browser that cannot present a certificate: the test sets the header the proxy would forward.
            mtls.header(SUBJECT_HEADER, "CN=bob,O=Example");
            assertEquals("CN=bob,O=Example", providerView(anonymous, mtls, SUBJECT_HEADER).get("header"));
        }
    }

    @Test
    void requiredClientCertificateRejectsAnonymousClients() throws Exception {
        try (var anonymous = HttpClient.newBuilder().sslContext(requiredMtls.sslContext()).build()) {
            assertThrows(IOException.class, () -> providerView(anonymous, requiredMtls, SUBJECT_HEADER));
        }
        try (var client = HttpClient.newBuilder().sslContext(requiredMtls.sslContext(ClientCertificate.generate("CN=carol"))).build()) {
            assertEquals("CN=carol", providerView(client, requiredMtls, SUBJECT_HEADER).get("header"));
        }
    }

    @Test
    void playwrightPresentsAClientCertificate() throws Exception {
        var certificate = ClientCertificate.generate("CN=erin,O=Example");
        var pfx = new java.io.ByteArrayOutputStream();
        certificate.getKeyStore().store(pfx, certificate.getPassword());
        var origin = java.net.URI.create(mtls.getBaseUrl());
        var clientCertificate = new com.microsoft.playwright.options.ClientCertificate(
                origin.getScheme() + "://" + origin.getAuthority())
                .setPfx(pfx.toByteArray()).setPassphrase(new String(certificate.getPassword()));
        try (var context = pw.newContext(options -> options.setClientCertificates(java.util.List.of(clientCertificate)))) {
            var page = context.newPage();
            page.navigate(mtls.getRealmUrl(realm.getName()) + "/custom-test-spi/request?header=" + SUBJECT_HEADER);
            assertTrue(page.locator("body").innerText().contains("header=CN=erin,O=Example"), page.content());
        }
    }

    private Map<String, String> providerView(HttpClient client, FrontProxy via, String header) throws Exception {
        var request = HttpRequest.newBuilder(URI.create(via.getRealmUrl(realm.getName()) + "/custom-test-spi/request?header=" + header))
                .GET().build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response.body());
        Map<String, String> values = new LinkedHashMap<>();
        response.body().lines().forEach(line -> {
            int separator = line.indexOf('=');
            values.put(line.substring(0, separator), line.substring(separator + 1));
        });
        return values;
    }
}
