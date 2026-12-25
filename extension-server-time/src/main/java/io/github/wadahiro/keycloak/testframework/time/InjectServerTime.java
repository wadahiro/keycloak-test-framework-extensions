package io.github.wadahiro.keycloak.testframework.time;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.extension.ExtendWith;

/** Injects the {@link ServerTime} of the selected Keycloak server. */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.FIELD)
@ExtendWith(ServerTimeReset.class)
public @interface InjectServerTime {
}
