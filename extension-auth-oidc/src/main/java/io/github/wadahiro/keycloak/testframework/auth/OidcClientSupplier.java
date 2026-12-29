package io.github.wadahiro.keycloak.testframework.auth;

import java.util.List;

import org.apache.http.client.HttpClient;
import org.apache.http.impl.client.CloseableHttpClient;
import org.keycloak.admin.client.resource.ClientResource;
import org.keycloak.representations.idm.ClientRepresentation;
import org.keycloak.testframework.injection.Dependency;
import org.keycloak.testframework.injection.DependenciesBuilder;
import org.keycloak.testframework.injection.InstanceContext;
import org.keycloak.testframework.injection.RequestedInstance;
import org.keycloak.testframework.injection.Supplier;
import org.keycloak.testframework.injection.SupplierHelpers;
import org.keycloak.testframework.oauth.TestApp;
import org.keycloak.testframework.realm.ClientBuilder;
import org.keycloak.testframework.realm.ClientConfig;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.server.KeycloakUrls;
import org.keycloak.testframework.ui.webdriver.ManagedWebDriver;

import io.github.wadahiro.keycloak.testframework.browser.BrowserEngine;
import io.github.wadahiro.keycloak.testframework.browser.BrowserSession;
import io.github.wadahiro.keycloak.testframework.browser.SeleniumBrowserSession;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;
import org.keycloak.testframework.util.ApiUtil;

/** Creates the {@link OidcClient} for {@link InjectOidcClient}, like the Framework's OAuth client supplier. */
public final class OidcClientSupplier implements Supplier<OidcClient, InjectOidcClient> {
    /**
     * Makes {@code realmRef} part of the instance's identity. The Framework looks instances up by type and ref only,
     * so {@link #compatible} alone cannot keep two fields that differ in {@code realmRef} apart: the second one would
     * get the first one's client. Without a {@code realmRef} the ref is unchanged.
     */
    @Override
    public String getRef(InjectOidcClient annotation) {
        return annotation.realmRef().isEmpty()
                ? Supplier.super.getRef(annotation)
                : annotation.ref() + "@" + annotation.realmRef();
    }

    @Override
    public List<Dependency> getDependencies(RequestedInstance<OidcClient, InjectOidcClient> context) {
        InjectOidcClient annotation = context.getAnnotation();
        DependenciesBuilder dependencies = DependenciesBuilder.create(KeycloakUrls.class)
                .add(HttpClient.class)
                .add(TestApp.class)
                .add(ManagedRealm.class, annotation.realmRef());
        if (annotation.browser() == BrowserEngine.SELENIUM) {
            dependencies.add(ManagedWebDriver.class, annotation.webDriverRef());
        } else if (annotation.browser() == BrowserEngine.PLAYWRIGHT) {
            dependencies.add(ManagedPlaywright.class, annotation.playwrightRef());
        }
        return dependencies.build();
    }

    @Override
    public OidcClient getValue(InstanceContext<OidcClient, InjectOidcClient> context) {
        InjectOidcClient annotation = context.getAnnotation();
        KeycloakUrls urls = context.getDependency(KeycloakUrls.class);
        CloseableHttpClient httpClient = (CloseableHttpClient) context.getDependency(HttpClient.class);
        ManagedWebDriver browser = annotation.browser() == BrowserEngine.SELENIUM
                ? context.getDependency(ManagedWebDriver.class, annotation.webDriverRef()) : null;
        BrowserSession session = annotation.browser() == BrowserEngine.PLAYWRIGHT
                ? context.getDependency(ManagedPlaywright.class, annotation.playwrightRef()).session()
                : browser == null ? null : SeleniumBrowserSession.of(browser);
        TestApp testApp = context.getDependency(TestApp.class);
        ManagedRealm realm = context.getDependency(ManagedRealm.class, annotation.realmRef());
        String redirectUri = testApp.getRedirectionUri();

        ClientConfig config = SupplierHelpers.getInstance(annotation.config());
        ClientRepresentation representation = config.configure(ClientBuilder.create()).redirectUris(redirectUri).build();
        if (annotation.kcAdmin()) {
            representation.setAdminUrl(testApp.getAdminUri());
        }
        String clientId = representation.getClientId();
        if (!annotation.ref().isEmpty()) {
            clientId = clientId + "-" + annotation.ref();
            representation.setClientId(clientId);
        }
        String secret = representation.getSecret();
        String id = ApiUtil.getCreatedId(realm.admin().clients().create(representation));
        ClientResource clientResource = realm.admin().clients().get(id);
        if (annotation.adminApiAccess()) {
            ApiUtil.addAdminApiClientScope(realm.admin(), clientId);
        }
        OidcClient client = new OidcClient(urls.getBase(), httpClient, browser, session, clientResource);
        client.config().realm(realm.getName()).client(clientId, secret).redirectUri(redirectUri);
        return client;
    }

    @Override
    public boolean compatible(InstanceContext<OidcClient, InjectOidcClient> a,
            RequestedInstance<OidcClient, InjectOidcClient> b) {
        return a.getAnnotation().ref().equals(b.getAnnotation().ref())
                && a.getAnnotation().realmRef().equals(b.getAnnotation().realmRef())
                && a.getAnnotation().browser() == b.getAnnotation().browser()
                && a.getAnnotation().playwrightRef().equals(b.getAnnotation().playwrightRef());
    }

    @Override
    public void close(InstanceContext<OidcClient, InjectOidcClient> context) {
        context.getValue().close();
    }
}
