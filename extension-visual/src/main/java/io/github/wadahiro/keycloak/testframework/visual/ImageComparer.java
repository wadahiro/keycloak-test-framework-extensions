package io.github.wadahiro.keycloak.testframework.visual;

import java.awt.image.BufferedImage;

/**
 * Decides which pixels of two images differ. The engine does everything else: it handles a size difference before
 * calling, and applies the allowed percentage to the returned count. Implementations must be stateless.
 */
public interface ImageComparer {
    /** Short name printed in failure messages. */
    String name();

    /**
     * @param expected       the baseline, type ARGB
     * @param actual         the capture, same width and height as {@code expected}
     * @param pixelTolerance 0.0 to 1.0: two pixels differ when their colour distance exceeds this fraction of the
     *                       largest distance in the comparer's colour metric
     */
    Difference compare(BufferedImage expected, BufferedImage actual, double pixelTolerance);

    /**
     * @param differentPixels pixels that differ beyond the tolerance; pixels a comparer forgives, such as detected
     *                        anti-aliasing, are not counted
     * @param diffImage       an image of the same size that marks the differing pixels; may be null, in which case the
     *                        engine writes the actual image as the diff
     */
    record Difference(long differentPixels, BufferedImage diffImage) {}

    /**
     * The default: a pixelmatch-style comparer. It measures colour distance in YIQ space (closer to what people see
     * than RGB distance) and does not count pixels that only differ by anti-aliasing, which is the main source of
     * noise between two renderings of the same page.
     */
    static ImageComparer perceptual() {
        return PerceptualComparer.INSTANCE;
    }
}
