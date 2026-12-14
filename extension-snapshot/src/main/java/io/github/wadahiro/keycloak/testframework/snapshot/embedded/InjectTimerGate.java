package io.github.wadahiro.keycloak.testframework.snapshot.embedded;

import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Internal: lets the Framework request the timer gate's server configuration; no test uses it directly. */
@Retention(RetentionPolicy.RUNTIME)
@Target({})
public @interface InjectTimerGate {
}
