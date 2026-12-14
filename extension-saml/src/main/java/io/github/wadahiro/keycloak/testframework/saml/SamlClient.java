package io.github.wadahiro.keycloak.testframework.saml;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.onelogin.saml2.authn.AuthnRequest;
import com.onelogin.saml2.authn.SamlResponse;
import com.onelogin.saml2.settings.Saml2Settings;
import com.onelogin.saml2.settings.SettingsBuilder;
import io.github.wadahiro.keycloak.testframework.auth.InteractiveAuthenticationFlow;
import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;
import io.github.wadahiro.keycloak.testframework.browser.KeycloakLogin;
import io.github.wadahiro.keycloak.testframework.browser.SeleniumBrowserSession;
import org.keycloak.testframework.realm.ManagedClient;
import org.keycloak.testframework.ui.webdriver.ManagedWebDriver;

public final class SamlClient implements AutoCloseable {
    private final String keycloakBase;
    private final String realm;
    private final String clientId;
    private final SamlAcs acs;
    private final BrowserSession browser;
    private final ManagedClient managedClient;
    private final Map<String, String> clientAttributes;
    private final Runnable release;
    private final boolean view;
    private boolean closed;
    private String idpEntityId;
    private String ssoUrl;
    private String idpCertificate;

    SamlClient(String keycloakBase, String realm, String clientId, Map<String, String> clientAttributes, SamlAcs acs,
            BrowserSession browser, ManagedClient managedClient, Runnable release) {
        this.keycloakBase = keycloakBase;
        this.realm = realm;
        this.clientId = clientId;
        this.clientAttributes = clientAttributes == null ? Map.of() : Map.copyOf(clientAttributes);
        this.acs = acs;
        this.browser = browser;
        this.managedClient = managedClient;
        this.release = release;
        this.view = false;
    }

    private SamlClient(SamlClient base, BrowserSession browser) {
        this.keycloakBase = base.keycloakBase;
        this.realm = base.realm;
        this.clientId = base.clientId;
        this.clientAttributes = base.clientAttributes;
        this.acs = base.acs;
        this.browser = browser;
        this.managedClient = base.managedClient;
        this.release = base.release;
        this.view = true;
        this.idpEntityId = base.idpEntityId;
        this.ssoUrl = base.ssoUrl;
        this.idpCertificate = base.idpCertificate;
    }

    private BrowserSession session() {
        if (browser == null) {
            throw new IllegalStateException("SAML client " + clientId + " was injected with browser = NONE; "
                    + "call using(session) with the browser session to drive the login");
        }
        return browser;
    }

    /**
     * Returns a view of this client that drives logins in another browser session, for example
     * {@code PlaywrightBrowserSession.of(playwright)}. The view shares the assertion consumer service and the client
     * registration; closing it does nothing, the injected client owns them.
     */
    public SamlClient using(BrowserSession session) {
        ensureMetadata();
        return new SamlClient(this, session);
    }

    /**
     * Starts an SP-initiated login: sends a Redirect-binding AuthnRequest and expects the response to it.
     */
    public SamlLoginFlow startLogin() {
        BrowserSession target = session();
        ensureMetadata();
        try {
            Saml2Settings settings = settings();
            AuthnRequest request = new AuthnRequest(settings);
            String relayState = UUID.randomUUID().toString();
            CompletableFuture<SamlAcs.Received> response = acs.register(relayState);
            String destination = ssoUrl + "?SAMLRequest=" + encode(request.getEncodedAuthnRequest())
                    + "&RelayState=" + encode(relayState);
            target.navigate(destination);
            return new SamlLoginFlow(request.getId(), relayState, response, settings);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to start SAML login for client " + clientId, e);
        }
    }

    /**
     * Starts an IdP-initiated login at the client's IdP-initiated SSO URL
     * ({@code /realms/{realm}/protocol/saml/clients/{name}}). Keycloak sends the RelayState configured on the client,
     * if any. The flow accepts the next unsolicited response at the test ACS; there is no InResponseTo to match.
     */
    public SamlLoginFlow startIdpInitiatedLogin() {
        return startIdpInitiatedLogin(null);
    }

    /**
     * Starts an IdP-initiated login and asks Keycloak to send {@code relayState} instead of the client's configured
     * IdP-initiated RelayState.
     */
    public SamlLoginFlow startIdpInitiatedLogin(String relayState) {
        String destination = getIdpInitiatedSsoUrl();
        BrowserSession target = session();
        ensureMetadata();
        try {
            Saml2Settings settings = settings();
            CompletableFuture<SamlAcs.Received> response = acs.registerUnsolicited();
            if (relayState != null) destination += "?RelayState=" + encode(relayState);
            target.navigate(destination);
            return new SamlLoginFlow(null, null, response, settings);
        } catch (Exception e) {
            throw new IllegalStateException("Unable to start IdP-initiated SAML login for client " + clientId, e);
        }
    }

    public SamlLoginResult doIdpInitiatedLogin(String username, String password) {
        return submitLogin(startIdpInitiatedLogin(), username, password);
    }

    public SamlLoginResult doLogin(String username, String password) {
        return submitLogin(startLogin(), username, password);
    }

    private SamlLoginResult submitLogin(SamlLoginFlow flow, String username, String password) {
        KeycloakLogin.submit(session(), username, password);
        return flow.awaitResult(30, TimeUnit.SECONDS);
    }

    public String getClientId() {
        return clientId;
    }

    /** The URL of the local assertion consumer service that receives this client's responses. */
    public String getAcsUrl() {
        return acs.getUrl();
    }

    /** The client's {@code saml_idp_initiated_sso_url_name}, or {@code null} when IdP-initiated SSO is not set up. */
    public String getIdpInitiatedSsoUrlName() {
        String value = clientAttributes.get("saml_idp_initiated_sso_url_name");
        return value == null || value.isBlank() ? null : value;
    }

    /** The browser URL that starts IdP-initiated SSO for this client. */
    public String getIdpInitiatedSsoUrl() {
        String urlName = getIdpInitiatedSsoUrlName();
        if (urlName == null) {
            throw new IllegalStateException("SAML client " + clientId
                    + " has no IdP-initiated SSO URL name (saml_idp_initiated_sso_url_name)");
        }
        return keycloakBase + "/realms/" + encodePath(realm) + "/protocol/saml/clients/" + encodePath(urlName);
    }

    ManagedClient managedClient() {
        return managedClient;
    }

    private void ensureMetadata() {
        if (idpEntityId != null) return;
        String metadataUrl = keycloakBase + "/realms/" + encodePath(realm) + "/protocol/saml/descriptor";
        try (var stream = java.net.URI.create(metadataUrl).toURL().openStream()) {
            var factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            var document = factory.newDocumentBuilder().parse(stream);
            var root = document.getDocumentElement();
            idpEntityId = root.getAttribute("entityID");
            var endpoints = document.getElementsByTagNameNS("urn:oasis:names:tc:SAML:2.0:metadata", "SingleSignOnService");
            for (int i = 0; i < endpoints.getLength(); i++) {
                var endpoint = (org.w3c.dom.Element) endpoints.item(i);
                if ("urn:oasis:names:tc:SAML:2.0:bindings:HTTP-Redirect".equals(endpoint.getAttribute("Binding"))) {
                    ssoUrl = endpoint.getAttribute("Location");
                    break;
                }
            }
            var certificates = document.getElementsByTagNameNS("urn:oasis:names:tc:SAML:2.0:metadata", "KeyDescriptor");
            for (int i = 0; i < certificates.getLength() && idpCertificate == null; i++) {
                var descriptor = (org.w3c.dom.Element) certificates.item(i);
                String use = descriptor.getAttribute("use");
                if (!use.isEmpty() && !"signing".equals(use)) continue;
                var cert = descriptor.getElementsByTagNameNS("http://www.w3.org/2000/09/xmldsig#", "X509Certificate");
                if (cert.getLength() > 0) idpCertificate = cert.item(0).getTextContent().replaceAll("\\s", "");
            }
            if (idpEntityId.isBlank() || ssoUrl == null || idpCertificate == null) {
                throw new IllegalStateException("Keycloak SAML metadata is missing entity ID, Redirect SSO, or signing certificate: " + metadataUrl);
            }
        } catch (Exception e) {
            throw new IllegalStateException("Unable to read Keycloak SAML metadata from " + metadataUrl, e);
        }
    }

    private Saml2Settings settings() throws Exception {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("onelogin.saml2.strict", true);
        values.put("onelogin.saml2.debug", false);
        values.put("onelogin.saml2.sp.entityid", clientId);
        values.put("onelogin.saml2.sp.assertion_consumer_service.url", acs.getUrl());
        values.put("onelogin.saml2.sp.assertion_consumer_service.binding", "urn:oasis:names:tc:SAML:2.0:bindings:HTTP-POST");
        values.put("onelogin.saml2.idp.entityid", idpEntityId);
        values.put("onelogin.saml2.idp.single_sign_on_service.url", ssoUrl);
        values.put("onelogin.saml2.idp.single_sign_on_service.binding", "urn:oasis:names:tc:SAML:2.0:bindings:HTTP-Redirect");
        values.put("onelogin.saml2.idp.x509cert", "-----BEGIN CERTIFICATE-----\n" + idpCertificate + "\n-----END CERTIFICATE-----");
        values.put("onelogin.saml2.security.want_xml_validation", true);
        return new SettingsBuilder().fromValues(values).build();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static String encodePath(String value) {
        return encode(value).replace("+", "%20");
    }

    /**
     * Stops the local ACS and releases the Keycloak client: a temporary client is deleted, and an existing client's
     * redirect URIs and POST assertion consumer URL are restored. Calling it again has no effect.
     */
    @Override
    public synchronized void close() {
        if (view || closed) return;
        closed = true;
        try {
            acs.close();
        } finally {
            release.run();
        }
    }

    public final class SamlLoginFlow implements InteractiveAuthenticationFlow {
        private final String requestId;
        private final String relayState;
        private final CompletableFuture<SamlAcs.Received> response;
        private final Saml2Settings settings;

        private SamlLoginFlow(String requestId, String relayState, CompletableFuture<SamlAcs.Received> response,
                Saml2Settings settings) {
            this.requestId = requestId;
            this.relayState = relayState;
            this.response = response;
            this.settings = settings;
        }

        /**
         * Returns the Framework-managed browser used to start this login.
         * Use it to drive custom authenticators, required actions, and other interactive steps.
         */
        @Override
        public BrowserSession browser() {
            return session();
        }

        public SamlLoginResult awaitResult(long timeout, TimeUnit unit) {
            SamlAcs.Received received = acs.await(relayState, response, timeout, unit);
            String encodedResponse = received.samlResponse();
            try {
                SamlResponse samlResponse = new SamlResponse(settings, acs.getUrl(), encodedResponse);
                // An IdP-initiated response answers no request, so it is validated without an InResponseTo.
                boolean valid = requestId == null ? samlResponse.isValid() : samlResponse.isValid(requestId);
                if (!valid) {
                    throw new IllegalStateException("Keycloak returned an invalid SAML response", samlResponse.getValidationException());
                }
                return new SamlLoginResult(samlResponse.getNameId(), samlResponse.getNameIdFormat(),
                        samlResponse.getSessionIndex(), samlResponse.getId(), extractAttributes(encodedResponse),
                        received.relayState());
            } catch (IllegalStateException e) {
                throw e;
            } catch (Exception e) {
                throw new IllegalStateException("Unable to validate Keycloak SAML response", e);
            }
        }
    }

    private static Map<String, List<String>> extractAttributes(String encodedResponse) throws Exception {
        byte[] xml = java.util.Base64.getDecoder().decode(encodedResponse);
        var factory = javax.xml.parsers.DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
        factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
        var document = factory.newDocumentBuilder().parse(new java.io.ByteArrayInputStream(xml));
        var attributes = new LinkedHashMap<String, List<String>>();
        var elements = document.getElementsByTagNameNS("urn:oasis:names:tc:SAML:2.0:assertion", "Attribute");
        for (int i = 0; i < elements.getLength(); i++) {
            var attribute = (org.w3c.dom.Element) elements.item(i);
            List<String> values = attributes.computeIfAbsent(attribute.getAttribute("Name"), ignored -> new ArrayList<>());
            var attributeValues = attribute.getElementsByTagNameNS("urn:oasis:names:tc:SAML:2.0:assertion", "AttributeValue");
            for (int j = 0; j < attributeValues.getLength(); j++) {
                values.add(attributeValues.item(j).getTextContent());
            }
        }
        return attributes;
    }
}
