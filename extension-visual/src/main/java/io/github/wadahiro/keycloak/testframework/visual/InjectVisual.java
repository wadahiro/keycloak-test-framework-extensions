package io.github.wadahiro.keycloak.testframework.visual;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.keycloak.testframework.injection.LifeCycle;

/** Injects a {@link Visual}. It has no browser dependency: the page is passed to each call. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface InjectVisual {
    /** Visual keeps no state between calls except a list of results for the report. */
    LifeCycle lifecycle() default LifeCycle.CLASS;
}
