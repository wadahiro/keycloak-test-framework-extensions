package io.github.wadahiro.keycloak.testframework.saml;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.keycloak.testframework.injection.LifeCycle;
import io.github.wadahiro.keycloak.testframework.browser.BrowserEngine;
import org.keycloak.testframework.realm.ClientConfig;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface InjectSamlClient {
    /**
     * Configuration of the temporary SAML client created for the test.
     * It must stay at its default when {@link #clientId()} selects an existing client.
     */
    Class<? extends ClientConfig> config() default DefaultSamlClientConfiguration.class;

    /**
     * Client ID (SAML entity ID) of an existing SAML client in the realm, for example one imported from realm JSON.
     * When set, no client is created: the client's POST assertion consumer URL is temporarily pointed at the
     * test's local ACS, which is also added to its redirect URIs, and both are restored when the injected value
     * is closed. All other client settings are used as configured.
     */
    String clientId() default "";

    LifeCycle lifecycle() default LifeCycle.CLASS;
    String ref() default "";
    String realmRef() default "";
    String webDriverRef() default "";

    /**
     * The browser that {@link SamlClient#startLogin()} drives: the test's Playwright session by default, the
     * Framework's Selenium browser for tests that use its page objects, or none when logins run through
     * {@link SamlClient#using}. Only the requested browser is started.
     */
    BrowserEngine browser() default BrowserEngine.PLAYWRIGHT;

    /** Which {@code @InjectPlaywright} session to use when {@link #browser()} is PLAYWRIGHT; same {@code ref} as that field. */
    String playwrightRef() default "";
}
