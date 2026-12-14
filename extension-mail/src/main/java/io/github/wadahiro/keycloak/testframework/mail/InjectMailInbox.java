package io.github.wadahiro.keycloak.testframework.mail;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.keycloak.testframework.injection.LifeCycle;

/**
 * Injects a {@link MailInbox} over the Framework's in-memory SMTP server and points the injected realm at it.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface InjectMailInbox {
    /** Use {@link LifeCycle#CLASS} (or narrower) when the class also uses {@code @InjectSnapshot}. */
    LifeCycle lifecycle() default LifeCycle.CLASS;
}
