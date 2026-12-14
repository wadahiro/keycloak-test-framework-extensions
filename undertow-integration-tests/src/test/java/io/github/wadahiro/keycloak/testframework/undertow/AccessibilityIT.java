package io.github.wadahiro.keycloak.testframework.undertow;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;

import com.deque.html.axecore.results.Rule;
import com.microsoft.playwright.Page;

import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.playwright.Accessibility;
import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;

/**
 * axe-core on Keycloak's own login pages: no critical or serious WCAG A/AA violation beyond the ones that the stock
 * themes of Keycloak 15 to 25 are known to have. A project with its own theme would leave {@code KNOWN} empty.
 */
@KeycloakIntegrationTest
public class AccessibilityIT {
    /** Findings of the stock login theme before Keycloak 26: low contrast and a missing {@code lang} on {@code <html>}. */
    private static final java.util.Set<String> KNOWN = java.util.Set.of("color-contrast", "html-has-lang");

    @InjectRealm(config = A11yRealm.class)
    ManagedRealm realm;

    @InjectOidcClient
    OidcClient app;

    @InjectPlaywright
    ManagedPlaywright pw;

    @Test
    void loginPage() {
        Page page = pw.page();
        page.navigate(app.loginForm().build());
        page.locator("#username").waitFor();
        assertNoSeriousViolations(page);
    }

    @Test
    void resetPasswordPage() {
        Page page = pw.page();
        page.navigate(app.loginForm().build());
        page.locator("a[href*='reset-credentials']").first().click();
        page.locator("#username").waitFor();
        assertNoSeriousViolations(page);
    }

    @Test
    void registerPage() {
        Page page = pw.page();
        page.navigate(app.loginForm().build());
        page.locator("a[href*='registration']").first().click();
        page.locator("#password-confirm").waitFor();
        assertNoSeriousViolations(page);
    }

    /** Guards the checks above: a page with a known fault must be reported, or "no violations" proves nothing. */
    @Test
    void theCheckerReportsAKnownFault() {
        Page page = pw.page();
        page.setContent("<html lang=\"en\"><head><title>t</title></head><body><main><img src=\"x.png\"></main></body></html>");
        List<String> ids = Accessibility.violations(page).stream().map(Rule::getId).toList();
        assertTrue(ids.contains("image-alt"), "axe did not report the missing alternative text: " + ids);
        org.junit.jupiter.api.Assertions.assertThrows(AssertionError.class, () -> Accessibility.assertNoViolations(page));
    }

    /** Minor and moderate findings are not failed in this sample. */
    private static void assertNoSeriousViolations(Page page) {
        List<Rule> all = Accessibility.violations(page);
        List<Rule> serious = all.stream().filter(r -> "critical".equals(r.getImpact()) || "serious".equals(r.getImpact()))
                .filter(r -> !KNOWN.contains(r.getId())).toList();
        assertTrue(serious.isEmpty(), "serious accessibility violations on " + page.url() + ": "
                + serious.stream().map(Rule::getId).toList());
    }

    public static class A11yRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.registrationAllowed(true).resetPasswordAllowed(true);
        }
    }
}
