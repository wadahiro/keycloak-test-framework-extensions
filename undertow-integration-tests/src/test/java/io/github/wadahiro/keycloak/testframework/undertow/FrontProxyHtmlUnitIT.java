package io.github.wadahiro.keycloak.testframework.undertow;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.injection.LifeCycle;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.ui.annotations.InjectWebDriver;
import org.keycloak.testframework.ui.webdriver.ManagedWebDriver;
import org.openqa.selenium.htmlunit.HtmlUnitDriver;

import io.github.wadahiro.keycloak.testframework.proxy.ClientCertificate;
import io.github.wadahiro.keycloak.testframework.proxy.FrontProxy;
import io.github.wadahiro.keycloak.testframework.proxy.FrontProxyBrowser;
import io.github.wadahiro.keycloak.testframework.proxy.InjectFrontProxy;

/**
 * The Selenium-only part of the front proxy tests: HtmlUnit can present a client certificate, which
 * {@link FrontProxyBrowser} sets up. The rest of the proxy tests run in Playwright.
 */
@KeycloakIntegrationTest(config = FrontProxyIT.ForwardedHeadersServerConfig.class)
class FrontProxyHtmlUnitIT {
    private static final String SUBJECT_HEADER = "X-Client-Cert-Subject";
    private static final String CERTIFICATE_HEADER = "X-Client-Cert";

    @InjectRealm
    ManagedRealm realm;

    @InjectFrontProxy(ref = "mtls", tls = true, clientAuth = FrontProxy.ClientAuth.WANT,
            clientCertificateSubjectHeader = SUBJECT_HEADER, clientCertificateHeader = CERTIFICATE_HEADER)
    FrontProxy mtls;

    @InjectWebDriver(lifecycle = LifeCycle.CLASS)
    ManagedWebDriver browser;

    @Test
    void htmlUnitPresentsAClientCertificate() {
        assumeTrue(browser.driver() instanceof HtmlUnitDriver, "Only the htmlunit browser can present a client certificate");
        FrontProxyBrowser.presentClientCertificate(browser, mtls, ClientCertificate.generate("CN=dave,O=Example"));

        browser.driver().get(mtls.getRealmUrl(realm.getName()) + "/custom-test-spi/request?header=" + SUBJECT_HEADER);

        assertTrue(browser.driver().getPageSource().contains("header=CN=dave,O=Example"), browser.driver().getPageSource());
    }
}
