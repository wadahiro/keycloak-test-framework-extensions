# Visual regression tests

`keycloak-test-framework-visual` compares screenshots of Keycloak pages with baseline images kept in your test sources. Use it to catch unintended changes to a custom theme, or after a Keycloak upgrade.

Add it with group id `io.github.wadahiro.keycloak.testframework` and test scope (the version comes from the BOM, see [setup](setup.md)). It brings the Playwright extension with it. The example also uses `keycloak-test-framework-auth-oidc` and `ProviderFiles` (`keycloak-test-framework-provider-files`, which the adapters bring; on the embedded server add it).

Contents: [example](#example), [API](#api), [baselines](#baselines), [settings](#settings).

## Example

The classes are in the packages `...testframework.visual` (`InjectVisual`, `Visual`, `VisualOptions`), `...testframework.playwright`, `...testframework.auth` and `...testframework.providers`, all below `io.github.wadahiro.keycloak`.

```java
import com.microsoft.playwright.Page;
import io.github.wadahiro.keycloak.testframework.auth.InjectOidcClient;
import io.github.wadahiro.keycloak.testframework.auth.OidcClient;
import io.github.wadahiro.keycloak.testframework.playwright.InjectPlaywright;
import io.github.wadahiro.keycloak.testframework.playwright.ManagedPlaywright;
import io.github.wadahiro.keycloak.testframework.providers.ProviderFiles;
import io.github.wadahiro.keycloak.testframework.visual.InjectVisual;
import io.github.wadahiro.keycloak.testframework.visual.Visual;
import org.junit.jupiter.api.Test;
import org.keycloak.testframework.annotations.InjectRealm;
import org.keycloak.testframework.annotations.KeycloakIntegrationTest;
import org.keycloak.testframework.realm.ManagedRealm;
import org.keycloak.testframework.realm.RealmBuilder;
import org.keycloak.testframework.realm.RealmConfig;
import org.keycloak.testframework.server.KeycloakServerConfig;
import org.keycloak.testframework.server.KeycloakServerConfigBuilder;

@KeycloakIntegrationTest(config = LoginThemeVisualIT.ThemeServer.class)
public class LoginThemeVisualIT {
    @InjectRealm(config = ThemedRealm.class)
    ManagedRealm realm;
    @InjectOidcClient
    OidcClient app;
    @InjectPlaywright
    ManagedPlaywright browser;
    @InjectVisual
    Visual visual;

    @Test
    void loginPage() {
        Page page = browser.page();
        page.navigate(app.loginForm().build());
        page.locator("#username").waitFor();          // the test decides when the page is ready
        visual.assertNoUnresolvedMessageKeys(page);
        visual.assertMatches("login", page);          // src/test/resources/visual/keycloak-26/login.png
    }

    public static class ThemeServer implements KeycloakServerConfig {
        @Override
        public KeycloakServerConfigBuilder configure(KeycloakServerConfigBuilder config) {
            return ProviderFiles.add(config, "src/test/resources/my-theme");
        }
    }

    public static class ThemedRealm implements RealmConfig {
        @Override
        public RealmBuilder configure(RealmBuilder realm) {
            return realm.loginTheme("my-theme");
        }
    }
}
```

The theme directory holds `META-INF/keycloak-themes.json` and `theme/<name>/login/...`. See [providers](providers.md) for other ways to deploy it.

## API

| `Visual` | |
| --- | --- |
| `assertMatches(name, page[, options])` | Compares a full-page capture |
| `assertMatches(name, locator[, options])` | Compares one element |
| `assertMatches(name, browserSession[, options])` | For a Playwright `BrowserSession`; other engines are refused |
| `assertMatches(name, bufferedImage)` | Compares an image captured elsewhere (no stabilisation, no masks) |
| `compare(name, page)`, `compare(name, page\|locator\|image, options)` | Returns a `VisualResult` (`status()`, `passed()`, `differentPercent()`, `actual()`, `diff()`) instead of failing on a mismatch |
| `assertNoUnresolvedMessageKeys(page, allowed...)` | Fails on `${key}`, `???key???` or a line that is one camelCase key, in visible text, title, button values, placeholders, titles, aria-labels and alt texts |
| `unresolvedMessageKeys(page)` | The same findings as a list |

A name may contain `/` segments of `[A-Za-z0-9._-]`, such as `ja/login`. `MessageKeys.findIn(text)` applies the message-key check to any string, such as a mail body.
A user name like `jDoe` looks like a key, so pass it as `allowed`.

`VisualOptions.defaults()` is immutable and offers:

| Method | Effect |
| --- | --- |
| `mask(selectors or locators)` | Paints the elements a solid colour; a mask that matches nothing fails the check |
| `pixelTolerance(0..1)`, `maxDifferentPercent(0..100)` | How far a pixel, and how many pixels, may differ |
| `viewport(w, h)`, `viewportOnly()` | Viewport for this capture; capture only the viewport |
| `style(css)`, `darkColorScheme()` | Extra CSS or dark colour scheme for the capture |
| `comparer(ImageComparer)` | Another comparison algorithm |

## Baselines

A baseline is `<baseline dir>/<runtime>/<name>.png`, where `<runtime>` is `keycloak-<major>` (browsers other than Chromium add `-<browser>`). Baselines are never created silently.
Record and compare them on one reference environment only, such as the official Playwright Java container pinned by digest, `mcr.microsoft.com/playwright/java:v<playwright.version>-noble@sha256:<digest>`. Set `kctf.visual.environment` to a name for it.

| `-Dkctf.visual.update=` | Missing baseline | Differing baseline |
| --- | --- | --- |
| `false` (default) | fail | fail |
| `missing` | write it | fail |
| `true` | write it | replace it |

When the run's environment differs from the recorded one (another environment name, or without one another OS, architecture, browser or browser version), `kctf.visual.environment.mismatch` decides:

| Value | Behaviour |
| --- | --- |
| `auto` (default) | `fail` when the `CI` environment variable is set, otherwise `skip` |
| `skip` | Capture and return `SKIPPED` with one warning; message-key checks still run |
| `fail` | Fail without comparing |
| `compare` | Compare anyway |

Updating in another environment (name, OS or architecture) is refused unless `-Dkctf.visual.update.force=true`. A browser-version change alone is allowed with `update=true`; re-record the whole directory then.

A failed check writes expected, actual and diff images (`<name>.expected.png`, `.actual.png`, `.diff.png`) under `target/visual/<runtime>`, and `target/visual/report.html`. Upload that directory from CI.

The report is one self-contained page with the images embedded, so `report.html` can be shared on its own. It contains the screenshots and failure messages, so share it as you would share those.
It lists the checks to review, compares them side by side, by swipe, onion skin, blink or diff, and boxes the changed regions (with the default comparer). Press `?` in the page for the keyboard shortcuts.
The page is in English or Japanese, following the browser language, and has switches for the language and the light or dark theme in its header; failure messages stay in English. To link to one check, append `#<runtime>/<name>`.

### Pixel tolerance

`pixelTolerance` is a fraction of the largest colour distance. Squared distances are compared, so the default `0.1` allows 1 % of the largest squared distance.
That is lenient for pale colours and thin glyphs. A grey change goes unnoticed up to about 26 of 255 levels at `0.1`, 7 at `0.03` and 2 at `0.01`.

A change that stays entirely below the tolerance **passes** and appears in no report.
For low-contrast content, set a lower `kctf.visual.pixelTolerance` (or `VisualOptions.pixelTolerance` per call), for example `0.03`, when baselines come from one pinned reference environment where rendering noise is small.

For a failed or re-recorded check, the report has a slider and a number field to preview any other tolerance, stricter or looser (default comparer only).
The preview does not change the verdict.

## Settings

| Key | Default | Meaning |
| --- | --- | --- |
| `kctf.visual.enabled` | `true` | `false` captures but does not compare |
| `kctf.visual.update` | `false` | `false`, `missing` or `true` |
| `kctf.visual.update.force` | `false` | Allow updating from another environment |
| `kctf.visual.baseline.dir` | `src/test/resources/visual` | Where baselines are read and written |
| `kctf.visual.output.dir` | `target/visual` | Failure images and report |
| `kctf.visual.runtime` | detected | Overrides `keycloak-<major>` |
| `kctf.visual.environment` | unset | Name of the reference environment |
| `kctf.visual.environment.mismatch` | `auto` | See above |
| `kctf.visual.pixelTolerance` | `0.1` | Default per-pixel tolerance, see [above](#pixel-tolerance) |
| `kctf.visual.maxDifferentPercent` | `0` | Default share of differing pixels |
| `kctf.visual.timeout` | `10000` | Screenshot timeout in ms |

The viewport comes from the Playwright session (`kctf.playwright.viewport`, 1280x800 by default).
