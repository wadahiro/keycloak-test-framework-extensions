package io.github.wadahiro.keycloak.testframework.playwright;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.keycloak.testframework.injection.LifeCycle;

/**
 * Injects an isolated Playwright browser session (one {@code BrowserContext}) whose base URL is the Keycloak server
 * started by the Framework. The browser process itself is shared by the whole test run.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface InjectPlaywright {
    /** METHOD gives every test a fresh context. CLASS keeps the Java object but still clears browser state after each test. GLOBAL is rejected. */
    LifeCycle lifecycle() default LifeCycle.METHOD;

    /** Distinguishes several sessions in one class, for example "admin" and "user". */
    String ref() default "";

    /** Customises the context options after the defaults of this module were applied. */
    Class<? extends PlaywrightContextConfig> config() default DefaultPlaywrightContextConfig.class;
}
