package io.github.wadahiro.keycloak.testframework.visual;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import javax.imageio.ImageIO;

import org.jboss.logging.Logger;

/** Compares an image with its baseline and writes the files. Knows no browser, so it is tested with prepared images. */
final class VisualEngine {
    private static final Logger LOG = Logger.getLogger(VisualEngine.class);
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static final Pattern SEGMENT = Pattern.compile("[A-Za-z0-9._-]+");

    private final VisualConfig config;
    private final String runtime;

    VisualEngine(VisualConfig config, String runtime) {
        this.config = config;
        this.runtime = runtime;
    }

    String runtime() { return runtime; }

    static void validateName(String name) {
        if (name == null || name.isEmpty()) throw new IllegalArgumentException("A visual check needs a name");
        for (String segment : name.split("/", -1)) {
            if (!SEGMENT.matcher(segment).matches() || segment.equals(".") || segment.equals("..")) {
                throw new IllegalArgumentException("Invalid visual check name '" + name
                        + "': use segments of [A-Za-z0-9._-] separated by '/', for example 'ja/login'");
            }
        }
    }

    VisualResult compare(String name, BufferedImage actualImage, VisualOptions options, BaselineEnvironment capturedEnv, String captureInfo) {
        validateName(name);
        BaselineEnvironment env = capturedEnv.withId(config.environment);
        String dirName = env.browser().equals("chromium") ? runtime : runtime + "-" + env.browser();
        Path baselineRoot = config.baselineDir.resolve(dirName);
        Path baseline = baselineRoot.resolve(name + ".png");
        Path out = config.outputDir.resolve(dirName);
        Path actual = out.resolve(name + ".actual.png");
        Path expected = out.resolve(name + ".expected.png");
        Path diff = out.resolve(name + ".diff.png");
        deleteIfExists(actual, expected, diff);

        ImageComparer comparer = options.comparer != null ? options.comparer : ImageComparer.perceptual();
        double tolerance = options.pixelTolerance != null ? options.pixelTolerance : config.pixelTolerance;
        double maxPercent = options.maxDifferentPercent != null ? options.maxDifferentPercent : config.maxDifferentPercent;
        BufferedImage actualArgb = toArgb(actualImage);

        if (!config.enabled) {
            write(actualArgb, actual);
            LOG.infof("Visual check '%s' captured but not compared (kctf.visual.enabled=false): %s", name, actual);
            return done(new VisualResult(name, VisualResult.Status.SKIPPED, 0, baseline, actual, null, null, ""), ReportDetail.of(dirName));
        }

        BaselineEnvironment recorded = BaselineEnvironment.read(baselineRoot.resolve("environment.properties"));
        boolean mismatch = recorded != null && recorded.differsFrom(env);
        if (mismatch && config.update != VisualConfig.Update.OFF) {
            boolean hard = recorded.hardDiffers(env);
            if (!config.forceUpdate && (hard || config.update == VisualConfig.Update.MISSING)) {
                throw new IllegalStateException("Refusing to update visual baselines in " + baselineRoot + ": they were recorded with "
                        + recorded.describe() + " but this run uses " + env.describe() + ". Record baselines on the reference environment, "
                        + "or pass -Dkctf.visual.update.force=true to override" + (hard ? "" : " (or use kctf.visual.update=true after a browser upgrade)") + ".");
            }
            LOG.warnf("Updating visual baselines recorded with %s from %s; re-record every baseline in %s so they stay consistent.",
                    recorded.describe(), env.describe(), baselineRoot);
        } else if (mismatch && Files.isRegularFile(baseline)) {
            VisualConfig.Mismatch mode = config.effectiveMismatch();
            if (mode == VisualConfig.Mismatch.SKIP) {
                write(actualArgb, actual);
                if (WARNED.add(baselineRoot + "|" + env.describe())) {
                    LOG.warnf("Visual checks are skipped: baselines in %s were recorded with %s but this run uses %s "
                            + "(set kctf.visual.environment.mismatch=compare to compare anyway).", baselineRoot, recorded.describe(), env.describe());
                }
                return done(new VisualResult(name, VisualResult.Status.SKIPPED, 0, baseline, actual, null, null, ""), ReportDetail.of(dirName));
            }
            if (mode == VisualConfig.Mismatch.FAIL) {
                write(actualArgb, actual);
                String msg = "Visual check '" + name + "' cannot be compared on " + dirName + ": baselines were recorded with " + recorded.describe()
                        + " but this run uses " + env.describe() + ".\n  actual:   " + actual
                        + "\nRun the visual checks on the reference environment, or set kctf.visual.environment.mismatch=skip (or compare) on this machine.";
                return done(new VisualResult(name, VisualResult.Status.ENVIRONMENT_MISMATCH, 0, baseline, actual, null, null, msg),
                        ReportDetail.single(dirName, actualArgb, recorded.describe(), env.describe()));
            }
        }

        if (!Files.isRegularFile(baseline)) {
            if (config.update != VisualConfig.Update.OFF) {
                writeBaseline(actualArgb, baseline, baselineRoot, env, name);
                write(actualArgb, actual);
                return done(new VisualResult(name, VisualResult.Status.BASELINE_WRITTEN, 0, baseline, actual, null, null, ""),
                        ReportDetail.single(dirName, actualArgb, "", ""));
            }
            write(actualArgb, actual);
            String msg = "Visual check '" + name + "' has no baseline on " + dirName + ": " + baseline + " does not exist\n"
                    + "  actual:   " + actual + "\n"
                    + "Review the actual image, then create the baseline on the reference environment with -Dkctf.visual.update=missing and commit it.";
            return done(new VisualResult(name, VisualResult.Status.MISSING_BASELINE, 0, baseline, actual, null, null, msg),
                    ReportDetail.single(dirName, actualArgb, "", ""));
        }

        BufferedImage expectedImage = toArgb(read(baseline));
        boolean sizeDiffers = expectedImage.getWidth() != actualArgb.getWidth() || expectedImage.getHeight() != actualArgb.getHeight();
        double percent;
        long pixels;
        BufferedImage diffImage;
        BufferedImage comparedExpected = expectedImage, comparedActual = actualArgb;
        if (sizeDiffers) {
            percent = 100;
            int w = Math.max(expectedImage.getWidth(), actualArgb.getWidth());
            int h = Math.max(expectedImage.getHeight(), actualArgb.getHeight());
            comparedExpected = canvas(expectedImage, w, h);
            comparedActual = canvas(actualArgb, w, h);
            ImageComparer.Difference d = comparer.compare(comparedExpected, comparedActual, tolerance);
            pixels = d.differentPixels();
            diffImage = d.diffImage();
        } else {
            ImageComparer.Difference d = comparer.compare(expectedImage, actualArgb, tolerance);
            pixels = d.differentPixels();
            percent = 100.0 * pixels / ((double) actualArgb.getWidth() * actualArgb.getHeight());
            diffImage = d.diffImage() != null ? d.diffImage() : actualArgb;
        }

        if (!sizeDiffers && percent <= maxPercent) {
            return done(new VisualResult(name, VisualResult.Status.MATCH, percent, baseline, null, null, null, ""), ReportDetail.of(dirName));
        }
        DiffRegions.Regions regions = comparer == PerceptualComparer.INSTANCE ? DiffRegions.find(diffImage) : DiffRegions.Regions.NONE;
        ReportDetail detail = new ReportDetail(dirName, ReportDetail.Size.of(expectedImage), ReportDetail.Size.of(actualArgb), regions,
                maxPercent, tolerance, comparer.name(), mismatch ? recorded.describe() : "", mismatch ? env.describe() : "",
                pixels,
                comparer == PerceptualComparer.INSTANCE ? PerceptualComparer.INSTANCE.thresholds(comparedExpected, comparedActual) : null);
        if (config.update == VisualConfig.Update.ALL) {
            write(expectedImage, expected);
            write(actualArgb, actual);
            writeBaseline(actualArgb, baseline, baselineRoot, env, name);
            return done(new VisualResult(name, VisualResult.Status.BASELINE_WRITTEN, percent, baseline, actual, expected, null, ""), detail);
        }

        write(actualArgb, actual);
        write(expectedImage, expected);
        write(diffImage, diff);
        StringBuilder msg = new StringBuilder("Visual check '").append(name).append("' failed on ").append(dirName).append(": ");
        if (sizeDiffers) {
            msg.append("image size differs (expected ").append(expectedImage.getWidth()).append('x').append(expectedImage.getHeight())
                    .append(", actual ").append(actualArgb.getWidth()).append('x').append(actualArgb.getHeight())
                    .append("), counted as 100.00% of pixels");
        } else {
            msg.append(percent(percent)).append(" of pixels differ (allowed ").append(percent(maxPercent))
                    .append(", pixel tolerance ").append(String.format(Locale.ROOT, "%.2f", tolerance))
                    .append(", comparer ").append(comparer.name()).append(')');
        }
        msg.append("\n  expected: ").append(expected)
                .append("\n  actual:   ").append(actual)
                .append("\n  diff:     ").append(diff)
                .append("\n  baseline: ").append(baseline)
                .append("\n  captured: ").append(captureInfo);
        if (mismatch) {
            msg.append("\n  Baselines were recorded with ").append(recorded.describe()).append("; this run uses ").append(env.describe()).append('.');
        }
        msg.append("\nIf the change is intended, rerun on the reference environment with -Dkctf.visual.update=true and commit the baseline.");
        return done(new VisualResult(name, sizeDiffers ? VisualResult.Status.SIZE_MISMATCH : VisualResult.Status.MISMATCH,
                percent, baseline, actual, expected, diff, msg.toString()), detail);
    }

    private VisualResult done(VisualResult result, ReportDetail detail) {
        VisualReport.add(result, detail, config.outputDir);
        return result;
    }

    static String percent(double value) {
        if (value > 0 && value < 0.01) return "<0.01%";
        return String.format(Locale.ROOT, "%.2f%%", value);
    }

    private void writeBaseline(BufferedImage image, Path baseline, Path root, BaselineEnvironment env, String name) {
        write(image, baseline);
        try {
            env.write(root.resolve("environment.properties"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        LOG.infof("Visual baseline written: %s (%dx%d, %s)", baseline, image.getWidth(), image.getHeight(), env.describe());
    }

    private static BufferedImage canvas(BufferedImage image, int w, int h) {
        if (image.getWidth() == w && image.getHeight() == h) return image;
        BufferedImage c = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = c.createGraphics();
        g.drawImage(image, 0, 0, null);
        g.dispose();
        return c;
    }

    static BufferedImage toArgb(BufferedImage image) {
        if (image.getType() == BufferedImage.TYPE_INT_ARGB) return image;
        BufferedImage c = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = c.createGraphics();
        g.drawImage(image, 0, 0, null);
        g.dispose();
        return c;
    }

    private static BufferedImage read(Path file) {
        try {
            BufferedImage image = ImageIO.read(file.toFile());
            if (image == null) throw new IllegalStateException("Not a readable image: " + file);
            return image;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void write(BufferedImage image, Path file) {
        try {
            Files.createDirectories(file.getParent());
            ImageIO.write(image, "png", file.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void deleteIfExists(Path... files) {
        for (Path f : files) {
            try {
                Files.deleteIfExists(f);
            } catch (IOException ignored) {
                // overwritten later
            }
        }
    }
}
