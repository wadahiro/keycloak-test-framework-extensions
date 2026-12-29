package io.github.wadahiro.keycloak.testframework.visual;

import java.awt.image.BufferedImage;

/** A Java implementation of the pixelmatch algorithm (YIQ colour distance and anti-aliasing detection). */
final class PerceptualComparer implements ImageComparer {
    static final PerceptualComparer INSTANCE = new PerceptualComparer();
    /** The colour that marks a differing pixel in the diff image. */
    static final int DIFFERENT = 0xFFFF0000;
    /** The largest possible YIQ delta. */
    private static final double MAX_YIQ = 35215;

    private PerceptualComparer() {}

    @Override
    public String name() { return "perceptual"; }

    @Override
    public Difference compare(BufferedImage expected, BufferedImage actual, double tolerance) {
        int w = expected.getWidth(), h = expected.getHeight();
        int[] a = pixels(expected), b = pixels(actual);
        BufferedImage diff = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        int[] out = new int[w * h];
        double maxDelta = MAX_YIQ * tolerance * tolerance;
        long count = 0;
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                double delta = a[i] == b[i] ? 0 : colorDelta(a[i], b[i], false);
                if (Math.abs(delta) > maxDelta) {
                    if (antialiased(a, x, y, w, h, b) || antialiased(b, x, y, w, h, a)) {
                        out[i] = 0xFFFFFF00;
                    } else {
                        out[i] = DIFFERENT;
                        count++;
                    }
                } else {
                    out[i] = fade(b[i]);
                }
            }
        }
        diff.setRGB(0, 0, w, h, out, 0, w);
        return new Difference(count, diff);
    }

    private static int[] pixels(BufferedImage image) {
        return image.getRGB(0, 0, image.getWidth(), image.getHeight(), null, 0, image.getWidth());
    }

    private static int fade(int argb) {
        double a = (argb >>> 24) / 255.0;
        int y = (int) Math.round(255 + (rgb2y(r(argb), g(argb), b(argb)) - 255) * 0.1 * a);
        return 0xFF000000 | (y << 16) | (y << 8) | y;
    }

    private static int a(int p) { return p >>> 24; }
    private static int r(int p) { return (p >> 16) & 0xFF; }
    private static int g(int p) { return (p >> 8) & 0xFF; }
    private static int b(int p) { return p & 0xFF; }

    private static double blend(double c, double alpha) { return 255 + (c - 255) * alpha; }

    private static double rgb2y(double r, double g, double b) { return r * 0.29889531 + g * 0.58662247 + b * 0.11448223; }
    private static double rgb2i(double r, double g, double b) { return r * 0.59597799 - g * 0.27417610 - b * 0.32180189; }
    private static double rgb2q(double r, double g, double b) { return r * 0.21147017 - g * 0.52261711 + b * 0.31114694; }

    /** Signed colour delta; negative when the second pixel is brighter. With {@code yOnly}, brightness only. */
    private static double colorDelta(int p1, int p2, boolean yOnly) {
        double r1 = r(p1), g1 = g(p1), b1 = b(p1), a1 = a(p1);
        double r2 = r(p2), g2 = g(p2), b2 = b(p2), a2 = a(p2);
        if (a1 == a2 && r1 == r2 && g1 == g2 && b1 == b2) return 0;
        if (a1 < 255) { a1 /= 255; r1 = blend(r1, a1); g1 = blend(g1, a1); b1 = blend(b1, a1); }
        if (a2 < 255) { a2 /= 255; r2 = blend(r2, a2); g2 = blend(g2, a2); b2 = blend(b2, a2); }
        double y1 = rgb2y(r1, g1, b1), y2 = rgb2y(r2, g2, b2);
        double y = y1 - y2;
        if (yOnly) return y;
        double i = rgb2i(r1, g1, b1) - rgb2i(r2, g2, b2);
        double q = rgb2q(r1, g1, b1) - rgb2q(r2, g2, b2);
        double delta = 0.5053 * y * y + 0.299 * i * i + 0.1957 * q * q;
        return y1 > y2 ? -delta : delta;
    }

    /** True when the pixel at (x1, y1) looks like anti-aliasing in {@code img}. */
    private static boolean antialiased(int[] img, int x1, int y1, int w, int h, int[] other) {
        int x0 = Math.max(x1 - 1, 0), y0 = Math.max(y1 - 1, 0);
        int x2 = Math.min(x1 + 1, w - 1), y2 = Math.min(y1 + 1, h - 1);
        int pos = y1 * w + x1;
        int zeroes = (x1 == x0 || x1 == x2 || y1 == y0 || y1 == y2) ? 1 : 0;
        double min = 0, max = 0;
        int minX = 0, minY = 0, maxX = 0, maxY = 0;
        for (int x = x0; x <= x2; x++) {
            for (int y = y0; y <= y2; y++) {
                if (x == x1 && y == y1) continue;
                double delta = colorDelta(img[pos], img[y * w + x], true);
                if (delta == 0) {
                    zeroes++;
                    if (zeroes > 2) return false;
                } else if (delta < min) {
                    min = delta; minX = x; minY = y;
                } else if (delta > max) {
                    max = delta; maxX = x; maxY = y;
                }
            }
        }
        if (min == 0 || max == 0) return false;
        return (hasManySiblings(img, minX, minY, w, h) && hasManySiblings(img, maxX, maxY, w, h))
                || (hasManySiblings(other, minX, minY, w, h) && hasManySiblings(other, maxX, maxY, w, h));
    }

    private static boolean hasManySiblings(int[] img, int x1, int y1, int w, int h) {
        int x0 = Math.max(x1 - 1, 0), y0 = Math.max(y1 - 1, 0);
        int x2 = Math.min(x1 + 1, w - 1), y2 = Math.min(y1 + 1, h - 1);
        int zeroes = (x1 == x0 || x1 == x2 || y1 == y0 || y1 == y2) ? 1 : 0;
        int pos = y1 * w + x1;
        for (int x = x0; x <= x2; x++) {
            for (int y = y0; y <= y2; y++) {
                if (x == x1 && y == y1) continue;
                if (img[pos] == img[y * w + x]) {
                    zeroes++;
                    if (zeroes > 2) return true;
                }
            }
        }
        return false;
    }
}
