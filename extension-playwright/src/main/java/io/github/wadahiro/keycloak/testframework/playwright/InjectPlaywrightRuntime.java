package io.github.wadahiro.keycloak.testframework.playwright;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.keycloak.testframework.injection.LifeCycle;

/** Rarely needed: injects the shared runtime itself. It exists because every supplier needs an annotation. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
public @interface InjectPlaywrightRuntime {
    LifeCycle lifecycle() default LifeCycle.GLOBAL;
}
