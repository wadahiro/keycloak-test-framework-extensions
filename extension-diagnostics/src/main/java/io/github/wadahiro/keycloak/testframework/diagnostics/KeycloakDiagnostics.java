package io.github.wadahiro.keycloak.testframework.diagnostics;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Writes the evidence of a failed test (server log, mail, realm state, a summary page) to
 * {@code target/kctf-diagnostics}. Put it next to {@code @KeycloakIntegrationTest}, or switch it on for every test with
 * {@code -Djunit.jupiter.extensions.autodetection.enabled=true}. See {@code docs/diagnostics.md}.
 */
@Documented
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
@ExtendWith(DiagnosticsExtension.class)
public @interface KeycloakDiagnostics {
    /** Usernames whose state is always part of the realm dump, besides the users the test is found to use. */
    String[] users() default {};

    /** Client ids whose state is always part of the realm dump. */
    String[] clients() default {};

    /** Group paths, such as {@code /staff/dev}, whose state is always part of the realm dump. */
    String[] groups() default {};
}
