package io.github.wadahiro.keycloak.testframework.visual;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Function;

import javax.imageio.ImageIO;

import com.microsoft.playwright.Browser;
import com.microsoft.playwright.Locator;
import com.microsoft.playwright.Page;
import com.microsoft.playwright.options.ColorScheme;
import com.microsoft.playwright.options.LoadState;
import com.microsoft.playwright.options.ReducedMotion;
import com.microsoft.playwright.options.ScreenshotAnimations;
import com.microsoft.playwright.options.ScreenshotCaret;
import com.microsoft.playwright.options.ScreenshotScale;
import com.microsoft.playwright.options.ViewportSize;

/** The one class that takes screenshots: makes the page repeatable, masks, and captures until two shots are identical. */
final class PlaywrightCapture {
    static final String MASK_COLOR = "#FF00FF";
    private static final int MAX_ATTEMPTS = 5;
    private static final String SETTLE = "async () => {"
            + " if (document.fonts && document.fonts.ready) await document.fonts.ready;"
            + " await Promise.all(Array.from(document.images).filter(i => !i.complete)"
            + "   .map(i => new Promise(r => { i.addEventListener('load', r); i.addEventListener('error', r); })));"
            + " }";

    record Captured(BufferedImage image, BaselineEnvironment env, String info) {}

    private PlaywrightCapture() {}

    static Captured page(Page page, VisualOptions o, int timeoutMillis) {
        return capture(page, o, timeoutMillis, masks -> shot(page, o, masks, timeoutMillis));
    }

    static Captured element(Locator element, VisualOptions o, int timeoutMillis) {
        return capture(element.page(), o, timeoutMillis, masks -> {
            Locator.ScreenshotOptions s = new Locator.ScreenshotOptions()
                    .setAnimations(ScreenshotAnimations.DISABLED).setCaret(ScreenshotCaret.HIDE)
                    .setScale(ScreenshotScale.CSS).setTimeout(timeoutMillis);
            if (!masks.isEmpty()) s.setMask(masks).setMaskColor(MASK_COLOR);
            if (o.style != null) s.setStyle(o.style);
            return element.screenshot(s);
        });
    }

    private static byte[] shot(Page page, VisualOptions o, List<Locator> masks, int timeoutMillis) {
        Page.ScreenshotOptions s = new Page.ScreenshotOptions()
                .setFullPage(!o.viewportOnly).setAnimations(ScreenshotAnimations.DISABLED).setCaret(ScreenshotCaret.HIDE)
                .setScale(ScreenshotScale.CSS).setTimeout(timeoutMillis);
        if (!masks.isEmpty()) s.setMask(masks).setMaskColor(MASK_COLOR);
        if (o.style != null) s.setStyle(o.style);
        return page.screenshot(s);
    }

    private static Captured capture(Page page, VisualOptions o, int timeoutMillis, Function<List<Locator>, byte[]> shot) {
        ViewportSize original = page.viewportSize();
        try {
            if (o.viewportWidth > 0) page.setViewportSize(o.viewportWidth, o.viewportHeight);
            page.emulateMedia(new Page.EmulateMediaOptions()
                    .setColorScheme(o.dark ? ColorScheme.DARK : ColorScheme.LIGHT).setReducedMotion(ReducedMotion.REDUCE));
            page.waitForLoadState(LoadState.LOAD, new Page.WaitForLoadStateOptions().setTimeout(timeoutMillis));
            page.evaluate(SETTLE);
            List<Locator> masks = resolveMasks(page, o);

            byte[] previous = null, current = null;
            boolean stable = false;
            for (int attempt = 0; attempt < MAX_ATTEMPTS && !stable; attempt++) {
                current = shot.apply(masks);
                stable = previous != null && Arrays.equals(previous, current);
                previous = current;
            }
            if (!stable) {
                throw new AssertionError("The page does not settle: " + MAX_ATTEMPTS + " consecutive screenshots of " + page.url()
                        + " were not identical. Wait for the content you expect before the visual check, or mask what keeps changing.");
            }
            BufferedImage image = decode(current);
            Browser browser = page.context().browser();
            BaselineEnvironment env = BaselineEnvironment.current(
                    browser == null ? "unknown" : browser.browserType().name(), browser == null ? "?" : browser.version());
            ViewportSize used = page.viewportSize();
            String info = image.getWidth() + "x" + image.getHeight() + " with " + env.browser() + " " + env.browserVersion()
                    + " on " + env.os() + (used == null ? "" : " (viewport " + used.width + "x" + used.height + ")");
            return new Captured(image, env, info);
        } finally {
            if (o.viewportWidth > 0 && original != null) page.setViewportSize(original.width, original.height);
        }
    }

    private static List<Locator> resolveMasks(Page page, VisualOptions o) {
        List<Locator> masks = new ArrayList<>(o.maskLocators);
        for (String selector : o.maskSelectors) masks.add(page.locator(selector));
        for (int i = 0; i < masks.size(); i++) {
            if (masks.get(i).count() == 0) {
                String what = i < o.maskLocators.size() ? masks.get(i).toString() : o.maskSelectors.get(i - o.maskLocators.size());
                throw new AssertionError("The visual mask " + what + " matches no element on " + page.url()
                        + ". A mask that matches nothing hides nothing; fix the selector or remove the mask.");
            }
        }
        return masks;
    }

    private static BufferedImage decode(byte[] png) {
        try {
            return ImageIO.read(new ByteArrayInputStream(png));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
