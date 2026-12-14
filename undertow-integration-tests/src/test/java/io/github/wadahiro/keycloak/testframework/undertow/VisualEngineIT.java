package io.github.wadahiro.keycloak.testframework.undertow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;

import com.microsoft.playwright.Page;

import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;
import io.github.wadahiro.keycloak.testframework.visual.InjectVisual;
import io.github.wadahiro.keycloak.testframework.visual.Visual;
import io.github.wadahiro.keycloak.testframework.visual.VisualOptions;
import io.github.wadahiro.keycloak.testframework.visual.VisualResult;

/** Proves the whole pipeline on any machine by recording its own temporary baselines. */
@KeycloakIntegrationTest
public class VisualEngineIT {
    @InjectOidcClient
    OidcClient app;

    @InjectPlaywright
    ManagedPlaywright browser;

    @InjectVisual
    Visual visual;

    private static final String[] KEYS = {"enabled", "baseline.dir", "output.dir", "update", "environment", "environment.mismatch"};
    private final java.util.Map<String, String> saved = new java.util.HashMap<>();
    private Path dir;

    @BeforeEach
    void ownBaselines() throws Exception {
        for (String k : KEYS) saved.put(k, System.getProperty("kctf.visual." + k));
        dir = Files.createTempDirectory("kctf-visual");
        System.setProperty("kctf.visual.enabled", "true");
        System.setProperty("kctf.visual.baseline.dir", dir.resolve("baselines").toString());
        System.setProperty("kctf.visual.output.dir", dir.resolve("out").toString());
        System.setProperty("kctf.visual.update", "false");
        System.setProperty("kctf.visual.environment", "");
        System.setProperty("kctf.visual.environment.mismatch", "compare");
    }

    @AfterEach
    void restore() {
        saved.forEach((k, v) -> {
            if (v == null) System.clearProperty("kctf.visual." + k);
            else System.setProperty("kctf.visual." + k, v);
        });
    }

    private Page loginPage() {
        Page page = browser.page();
        page.navigate(app.loginForm().build());
        page.locator("#username").waitFor();
        return page;
    }

    @Test
    void recordsMatchesAndDetectsAChange() {
        Page page = loginPage();
        VisualOptions mask = VisualOptions.defaults().mask("#username");

        assertEquals(VisualResult.Status.MISSING_BASELINE, visual.compare("login", page, mask).status());
        System.setProperty("kctf.visual.update", "missing");
        assertEquals(VisualResult.Status.BASELINE_WRITTEN, visual.compare("login", page, mask).status());
        System.setProperty("kctf.visual.update", "false");

        // a fresh navigation renders the same pixels
        page = loginPage();
        assertEquals(VisualResult.Status.MATCH, visual.compare("login", page, mask).status());

        // a style change is detected, with the three files and a message that names the check
        VisualResult changed = visual.compare("login", page, mask.style("#kc-login, .pf-c-button { background: #00aa00 !important }"));
        assertEquals(VisualResult.Status.MISMATCH, changed.status());
        assertTrue(changed.differentPercent() > 0);
        assertTrue(Files.exists(changed.expected()) && Files.exists(changed.actual()) && Files.exists(changed.diff()));
        assertTrue(changed.message().contains("Visual check 'login' failed"));
        assertTrue(Files.exists(dir.resolve("out/report.html")));
    }

    @Test
    void aMaskThatMatchesNothingFails() {
        Page page = loginPage();
        AssertionError e = assertThrows(AssertionError.class,
                () -> visual.compare("login", page, VisualOptions.defaults().mask("#does-not-exist")));
        assertTrue(e.getMessage().contains("#does-not-exist"));
    }

    @Test
    void elementCaptureAndUnresolvedKeys() {
        Page page = loginPage();
        System.setProperty("kctf.visual.update", "missing");
        assertEquals(VisualResult.Status.BASELINE_WRITTEN, visual.compare("form", page.locator("#kc-form-login"), VisualOptions.defaults()).status());

        page.evaluate("() => { document.querySelector('#username').placeholder = '${doLogIn}'; }");
        assertThrows(AssertionError.class, () -> visual.assertNoUnresolvedMessageKeys(page));
        visual.assertNoUnresolvedMessageKeys(page, "${doLogIn}");
    }
}
