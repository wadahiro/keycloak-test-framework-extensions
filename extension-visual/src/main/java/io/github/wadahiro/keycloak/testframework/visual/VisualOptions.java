package io.github.wadahiro.keycloak.testframework.visual;

import java.util.ArrayList;
import java.util.List;

import com.microsoft.playwright.Locator;

/**
 * Per-call capture and comparison settings. Immutable: every method returns a new instance, so a constant can be
 * shared between tests. Unset values fall back to the {@code kctf.visual.*} settings and then to the defaults.
 */
public final class VisualOptions {
    private static final VisualOptions DEFAULTS = new VisualOptions(List.of(), List.of(), null, null, 0, 0, false, null, null, false);

    final List<Locator> maskLocators;
    final List<String> maskSelectors;
    final Double pixelTolerance;
    final Double maxDifferentPercent;
    final int viewportWidth, viewportHeight;
    final boolean viewportOnly;
    final ImageComparer comparer;
    final String style;
    final boolean dark;

    private VisualOptions(List<Locator> maskLocators, List<String> maskSelectors, Double pixelTolerance, Double maxDifferentPercent,
            int viewportWidth, int viewportHeight, boolean viewportOnly, ImageComparer comparer, String style, boolean dark) {
        this.maskLocators = maskLocators;
        this.maskSelectors = maskSelectors;
        this.pixelTolerance = pixelTolerance;
        this.maxDifferentPercent = maxDifferentPercent;
        this.viewportWidth = viewportWidth;
        this.viewportHeight = viewportHeight;
        this.viewportOnly = viewportOnly;
        this.comparer = comparer;
        this.style = style;
        this.dark = dark;
    }

    /** No per-call overrides. */
    public static VisualOptions defaults() { return DEFAULTS; }

    /**
     * Excludes the area of every matched element from the comparison; the area is painted with a solid colour, so
     * personal or random data never reaches a baseline. A mask that matches nothing fails the check: a mask that
     * silently stops matching hides nothing.
     */
    public VisualOptions mask(Locator... elements) {
        List<Locator> all = new ArrayList<>(maskLocators);
        all.addAll(List.of(elements));
        return new VisualOptions(all, maskSelectors, pixelTolerance, maxDifferentPercent, viewportWidth, viewportHeight, viewportOnly, comparer, style, dark);
    }

    /** Like {@link #mask(Locator...)} with CSS selectors resolved against the page, so options can be constants. */
    public VisualOptions mask(String... cssSelectors) {
        List<String> all = new ArrayList<>(maskSelectors);
        all.addAll(List.of(cssSelectors));
        return new VisualOptions(maskLocators, all, pixelTolerance, maxDifferentPercent, viewportWidth, viewportHeight, viewportOnly, comparer, style, dark);
    }

    /**
     * 0.0 (identical) to 1.0 (anything): how far two pixels may differ and still count as equal, as a fraction of the
     * largest colour distance. Squared distances are compared, so the default 0.1 allows 1 % of the largest squared
     * distance, which lets through pale changes: a grey level can move by 26 of 255. Lower it, for example to 0.03,
     * where the capture is repeatable.
     */
    public VisualOptions pixelTolerance(double tolerance) {
        return new VisualOptions(maskLocators, maskSelectors, tolerance, maxDifferentPercent, viewportWidth, viewportHeight, viewportOnly, comparer, style, dark);
    }

    /** How many pixels may differ beyond the tolerance, as a percentage 0 to 100 of the image. Default 0. */
    public VisualOptions maxDifferentPercent(double percent) {
        return new VisualOptions(maskLocators, maskSelectors, pixelTolerance, percent, viewportWidth, viewportHeight, viewportOnly, comparer, style, dark);
    }

    /** Viewport in CSS pixels for this capture only; restored afterwards. */
    public VisualOptions viewport(int width, int height) {
        return new VisualOptions(maskLocators, maskSelectors, pixelTolerance, maxDifferentPercent, width, height, viewportOnly, comparer, style, dark);
    }

    /** Captures only the viewport instead of the whole page. */
    public VisualOptions viewportOnly() {
        return new VisualOptions(maskLocators, maskSelectors, pixelTolerance, maxDifferentPercent, viewportWidth, viewportHeight, true, comparer, style, dark);
    }

    /** The comparison algorithm for this call. Default {@link ImageComparer#perceptual()}. */
    public VisualOptions comparer(ImageComparer comparer) {
        return new VisualOptions(maskLocators, maskSelectors, pixelTolerance, maxDifferentPercent, viewportWidth, viewportHeight, viewportOnly, comparer, style, dark);
    }

    /** Extra CSS applied for the capture only, for example to hide an element. */
    public VisualOptions style(String css) {
        return new VisualOptions(maskLocators, maskSelectors, pixelTolerance, maxDifferentPercent, viewportWidth, viewportHeight, viewportOnly, comparer, css, dark);
    }

    /** Emulates {@code prefers-color-scheme: dark}; the default is light. */
    public VisualOptions darkColorScheme() {
        return new VisualOptions(maskLocators, maskSelectors, pixelTolerance, maxDifferentPercent, viewportWidth, viewportHeight, viewportOnly, comparer, style, true);
    }
}
