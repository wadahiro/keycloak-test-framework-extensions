package io.github.wadahiro.keycloak.testframework.auth;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.keycloak.testframework.injection.LifeCycle;
import io.github.wadahiro.keycloak.testframework.browser.BrowserEngine;
import org.keycloak.testframework.oauth.DefaultOAuthClientConfiguration;
import org.keycloak.testframework.realm.ClientConfig;

/**
 * Injects an {@link OidcClient}: the Framework's OAuth client, created for the test's realm, that does not have to
 * own a Selenium browser. Logins run in the test's Playwright session by default. Keep {@code @InjectOAuthClient}, or
 * set {@code browser = SELENIUM}, for tests that use the Framework's page objects.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface InjectOidcClient {
    Class<? extends ClientConfig> config() default DefaultOAuthClientConfiguration.class;

    LifeCycle lifecycle() default LifeCycle.CLASS;

    String ref() default "";

    String realmRef() default "";

    String webDriverRef() default "";

    boolean kcAdmin() default false;

    boolean adminApiAccess() default false;

    /**
     * The browser that {@link OidcClient#startLogin()} drives: the test's Playwright session by default, the
     * Framework's Selenium browser for tests that use its page objects, or none when logins run through
     * {@link OidcClient#using}. Only the requested browser is started. Framework browser methods of the client, such as
     * {@code doLogin()}, run in that browser too; with {@link BrowserEngine#NONE} they fail.
     */
    BrowserEngine browser() default BrowserEngine.PLAYWRIGHT;

    /** Which {@code @InjectPlaywright} session to use when {@link #browser()} is PLAYWRIGHT; same {@code ref} as that field. */
    String playwrightRef() default "";
}
