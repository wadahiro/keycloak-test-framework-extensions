package io.github.wadahiro.keycloak.testframework.visual;

import static org.junit.jupiter.api.Assertions.*;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VisualUnitTest {
    @TempDir Path tmp;
    static final BaselineEnvironment ENV = new BaselineEnvironment("", "chromium", "1.0", "Linux", "amd64");

    static BufferedImage solid(int w, int h, Color c) {
        BufferedImage i = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = i.createGraphics();
        g.setColor(c);
        g.fillRect(0, 0, w, h);
        g.dispose();
        return i;
    }

    VisualEngine engine(VisualConfig.Update update, boolean enabled, double maxPercent) {
        return engine(update, enabled, maxPercent, "", VisualConfig.Mismatch.COMPARE, false);
    }

    VisualEngine engine(VisualConfig.Update update, boolean enabled, double maxPercent, String environment, VisualConfig.Mismatch mismatch, boolean force) {
        return new VisualEngine(new VisualConfig(enabled, update, tmp.resolve("base"), tmp.resolve("out"), "", 1000, 0.1, maxPercent,
                environment, mismatch, force), "keycloak-26");
    }

    static BufferedImage white() { return solid(10, 10, Color.WHITE); }

    @Test
    void comparerCountsRealDifferencesAndMarksThem() {
        BufferedImage a = solid(20, 20, Color.WHITE), b = solid(20, 20, Color.WHITE);
        assertEquals(0, ImageComparer.perceptual().compare(a, b, 0.1).differentPixels());
        b.setRGB(5, 5, Color.RED.getRGB());
        var d = ImageComparer.perceptual().compare(a, b, 0.1);
        assertEquals(1, d.differentPixels());
        assertEquals(0xFFFF0000, d.diffImage().getRGB(5, 5));
    }

    @Test
    void comparerToleratesSmallColourNoiseButNotOtherColours() {
        BufferedImage a = solid(10, 10, new Color(200, 200, 200)), b = solid(10, 10, new Color(202, 200, 200));
        assertEquals(0, ImageComparer.perceptual().compare(a, b, 0.1).differentPixels());
        assertEquals(100, ImageComparer.perceptual().compare(a, solid(10, 10, new Color(40, 90, 200)), 0.1).differentPixels());
    }

    @Test
    void comparerForgivesAntiAliasedEdges() {
        // a black/white vertical edge; the second image has one grey edge pixel per row (anti-aliasing)
        BufferedImage a = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB), b = new BufferedImage(10, 10, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 10; y++) for (int x = 0; x < 10; x++) {
            a.setRGB(x, y, x < 5 ? 0xFF000000 : 0xFFFFFFFF);
            b.setRGB(x, y, x < 5 ? 0xFF000000 : 0xFFFFFFFF);
        }
        for (int y = 0; y < 10; y++) b.setRGB(4, y, 0xFF808080);
        assertEquals(0, ImageComparer.perceptual().compare(a, b, 0.1).differentPixels());
    }

    @Test
    void missingBaselineFailsUnlessUpdateWrites() {
        VisualResult r = engine(VisualConfig.Update.OFF, true, 0).compare("login", solid(8, 8, Color.WHITE), VisualOptions.defaults(), ENV, "8x8");
        assertEquals(VisualResult.Status.MISSING_BASELINE, r.status());
        assertFalse(r.passed());
        assertTrue(Files.exists(r.actual()));
        assertFalse(Files.exists(r.baseline()));
        assertTrue(r.message().contains("-Dkctf.visual.update=missing"));

        VisualResult w = engine(VisualConfig.Update.MISSING, true, 0).compare("login", solid(8, 8, Color.WHITE), VisualOptions.defaults(), ENV, "8x8");
        assertEquals(VisualResult.Status.BASELINE_WRITTEN, w.status());
        assertTrue(Files.exists(w.baseline()));
        assertTrue(Files.exists(tmp.resolve("base/keycloak-26/environment.properties")));
    }

    @Test
    void matchMismatchAndUpdateModes() throws Exception {
        engine(VisualConfig.Update.MISSING, true, 0).compare("p/a", solid(10, 10, Color.WHITE), VisualOptions.defaults(), ENV, "");
        assertEquals(VisualResult.Status.MATCH, engine(VisualConfig.Update.OFF, true, 0).compare("p/a", solid(10, 10, Color.WHITE), VisualOptions.defaults(), ENV, "").status());

        BufferedImage changed = solid(10, 10, Color.WHITE);
        for (int x = 0; x < 10; x++) changed.setRGB(x, 0, Color.BLACK.getRGB());
        VisualResult m = engine(VisualConfig.Update.OFF, true, 0).compare("p/a", changed, VisualOptions.defaults(), ENV, "10x10 chromium");
        assertEquals(VisualResult.Status.MISMATCH, m.status());
        assertEquals(10.0, m.differentPercent(), 0.001);
        assertTrue(m.message().contains("10.00% of pixels differ"));
        assertTrue(Files.exists(m.expected()) && Files.exists(m.actual()) && Files.exists(m.diff()));

        assertEquals(VisualResult.Status.MATCH, engine(VisualConfig.Update.OFF, true, 10).compare("p/a", changed, VisualOptions.defaults(), ENV, "").status());
        assertEquals(VisualResult.Status.MATCH, engine(VisualConfig.Update.OFF, true, 0).compare("p/a", changed, VisualOptions.defaults().maxDifferentPercent(10), ENV, "").status());
        // missing mode never replaces an existing baseline
        assertEquals(VisualResult.Status.MISMATCH, engine(VisualConfig.Update.MISSING, true, 0).compare("p/a", changed, VisualOptions.defaults(), ENV, "").status());
        // true replaces it, then it matches
        assertEquals(VisualResult.Status.BASELINE_WRITTEN, engine(VisualConfig.Update.ALL, true, 0).compare("p/a", changed, VisualOptions.defaults(), ENV, "").status());
        assertEquals(VisualResult.Status.MATCH, engine(VisualConfig.Update.OFF, true, 0).compare("p/a", changed, VisualOptions.defaults(), ENV, "").status());
    }

    @Test
    void sizeDifferenceAlwaysFailsAndEnvironmentIsReported() {
        engine(VisualConfig.Update.MISSING, true, 0).compare("s", solid(10, 10, Color.WHITE), VisualOptions.defaults(), ENV, "");
        BaselineEnvironment other = new BaselineEnvironment("", "chromium", "2.0", "Mac OS X", "aarch64");
        VisualResult r = engine(VisualConfig.Update.OFF, true, 100).compare("s", solid(10, 12, Color.WHITE), VisualOptions.defaults(), other, "10x12");
        assertEquals(VisualResult.Status.SIZE_MISMATCH, r.status());
        assertEquals(100, r.differentPercent());
        assertTrue(r.message().contains("expected 10x10, actual 10x12"));
        assertTrue(r.message().contains("Baselines were recorded with chromium 1.0 on Linux"));
    }

    @Test
    void disabledSkipsComparisonAndOtherBrowsersGetOwnDirectory() {
        VisualResult s = engine(VisualConfig.Update.OFF, false, 0).compare("x", solid(4, 4, Color.WHITE), VisualOptions.defaults(), ENV, "");
        assertEquals(VisualResult.Status.SKIPPED, s.status());
        assertTrue(s.passed());
        VisualResult f = engine(VisualConfig.Update.MISSING, true, 0).compare("x", solid(4, 4, Color.WHITE), VisualOptions.defaults(),
                new BaselineEnvironment("", "firefox", "1", "Linux", "amd64"), "");
        assertTrue(f.baseline().toString().contains("keycloak-26-firefox"));
    }

    @Test
    void namesAreValidated() {
        for (String bad : new String[] {"", "../x", "a/../b", "a//b", "a b", "/abs", "a/"}) {
            assertThrows(IllegalArgumentException.class, () -> VisualEngine.validateName(bad), bad);
        }
        VisualEngine.validateName("ja/login");
        VisualEngine.validateName("my-theme/dark.login_2");
    }

    @Test
    void messageKeys() {
        assertEquals(List.of("${doLogIn}", "???registerTitle???", "loginAccountTitle"),
                MessageKeys.findIn("Sign in ${doLogIn}\nx ???registerTitle??? y\nloginAccountTitle\nSign in to your account\nuser@example.org\nhttp://localhost:8080/auth"));
        assertTrue(MessageKeys.findIn("jDoe", "jDoe").isEmpty());
        assertTrue(MessageKeys.findIn("Username or email").isEmpty());
    }

    @Test
    void runtimeNaming() {
        assertEquals("custom", RuntimeName.detect("custom"));
        // No adapter descriptor here, so the name comes from the Keycloak libraries on the class path (or is "default").
        assertTrue(RuntimeName.detect("").matches("default|keycloak-\\d+"));
        assertArrayEquals(new int[] {26, 8, 2}, RuntimeName.parse("26.8.2"));
        assertNull(RuntimeName.parse("x"));
    }

    @Test
    void anotherEnvironmentSkipsOrFailsInsteadOfProducingADiff() {
        engine(VisualConfig.Update.MISSING, true, 0, "ref-1", VisualConfig.Mismatch.FAIL, false).compare("e", white(), VisualOptions.defaults(), ENV, "");
        BufferedImage different = solid(10, 10, Color.BLACK);

        VisualResult skipped = engine(VisualConfig.Update.OFF, true, 0, "other", VisualConfig.Mismatch.SKIP, false).compare("e", different, VisualOptions.defaults(), ENV, "");
        assertEquals(VisualResult.Status.SKIPPED, skipped.status());
        assertTrue(skipped.passed());

        VisualResult failed = engine(VisualConfig.Update.OFF, true, 0, "other", VisualConfig.Mismatch.FAIL, false).compare("e", different, VisualOptions.defaults(), ENV, "");
        assertEquals(VisualResult.Status.ENVIRONMENT_MISMATCH, failed.status());
        assertFalse(failed.passed());
        assertTrue(failed.message().contains("ref-1: chromium 1.0") && failed.message().contains("other: chromium 1.0"));

        // compare mode compares anyway, and the same id matches
        assertEquals(VisualResult.Status.MISMATCH, engine(VisualConfig.Update.OFF, true, 0, "other", VisualConfig.Mismatch.COMPARE, false).compare("e", different, VisualOptions.defaults(), ENV, "").status());
        assertEquals(VisualResult.Status.MATCH, engine(VisualConfig.Update.OFF, true, 0, "ref-1", VisualConfig.Mismatch.FAIL, false).compare("e", white(), VisualOptions.defaults(), ENV, "").status());
    }

    @Test
    void updateIsRefusedOnAnotherEnvironmentUnlessForced() {
        engine(VisualConfig.Update.MISSING, true, 0, "ref-1", VisualConfig.Mismatch.FAIL, false).compare("u", white(), VisualOptions.defaults(), ENV, "");
        BufferedImage changed = solid(10, 10, Color.BLACK);
        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> engine(VisualConfig.Update.ALL, true, 0, "dev-machine", VisualConfig.Mismatch.SKIP, false).compare("u", changed, VisualOptions.defaults(), ENV, ""));
        assertTrue(e.getMessage().contains("Refusing to update") && e.getMessage().contains("kctf.visual.update.force=true"));
        assertEquals(VisualResult.Status.BASELINE_WRITTEN,
                engine(VisualConfig.Update.ALL, true, 0, "dev-machine", VisualConfig.Mismatch.SKIP, true).compare("u", changed, VisualOptions.defaults(), ENV, "").status());
    }

    @Test
    void browserUpgradeMayReRecordWithUpdateTrueButNotMissing() {
        engine(VisualConfig.Update.MISSING, true, 0, "ref-1", VisualConfig.Mismatch.FAIL, false).compare("b", white(), VisualOptions.defaults(), ENV, "");
        BaselineEnvironment newer = new BaselineEnvironment("", "chromium", "2.0", "Linux", "amd64");
        assertThrows(IllegalStateException.class,
                () -> engine(VisualConfig.Update.MISSING, true, 0, "ref-1", VisualConfig.Mismatch.FAIL, false).compare("b2", white(), VisualOptions.defaults(), newer, ""));
        VisualResult r = engine(VisualConfig.Update.ALL, true, 0, "ref-1", VisualConfig.Mismatch.FAIL, false).compare("b", solid(10, 10, Color.BLACK), VisualOptions.defaults(), newer, "");
        assertEquals(VisualResult.Status.BASELINE_WRITTEN, r.status());
        // the replaced image is kept for review: old as expected, new as actual
        assertTrue(Files.exists(r.expected()) && Files.exists(r.actual()));
        assertTrue(BaselineEnvironment.read(tmp.resolve("base/keycloak-26/environment.properties")).browserVersion().equals("2.0"));
    }

    @Test
    void environmentFileIsDeterministicAndUntouchedWhenUnchanged() throws Exception {
        Path file = tmp.resolve("env/environment.properties");
        ENV.write(file);
        String first = Files.readString(file);
        assertEquals("arch=amd64\nbrowser=chromium\nbrowserVersion=1.0\nid=\nos=Linux\n", first);
        long modified = Files.getLastModifiedTime(file).toMillis();
        Thread.sleep(20);
        ENV.write(file);
        assertEquals(modified, Files.getLastModifiedTime(file).toMillis());
        assertEquals(ENV, BaselineEnvironment.read(file));
    }

    /** The numbers the documentation gives for the scale of pixelTolerance. */
    @Test
    void toleranceScaleForGreyChanges() {
        double[][] limits = {{0.1, 26}, {0.03, 7}, {0.01, 2}};
        for (double[] limit : limits) {
            int unnoticed = (int) limit[1];
            BufferedImage a = solid(10, 10, new Color(200, 200, 200));
            assertEquals(0, ImageComparer.perceptual().compare(a, solid(10, 10, new Color(200 + unnoticed, 200 + unnoticed, 200 + unnoticed)), limit[0]).differentPixels());
            assertEquals(100, ImageComparer.perceptual().compare(a, solid(10, 10, new Color(201 + unnoticed, 201 + unnoticed, 201 + unnoticed)), limit[0]).differentPixels());
        }
    }

    @Test
    void thresholdMapAgreesWithTheComparerAtEveryTolerance() {
        java.util.Random random = new java.util.Random(1);
        BufferedImage a = solid(60, 60, Color.WHITE), b = solid(60, 60, Color.WHITE);
        for (int y = 0; y < 60; y++) for (int x = 0; x < 60; x++) {
            int grey = x < 30 ? 120 : random.nextInt(256);
            a.setRGB(x, y, new Color(grey, grey, grey).getRGB());
            boolean same = random.nextBoolean();
            b.setRGB(x, y, same ? a.getRGB(x, y) : new Color(random.nextInt(256), grey, Math.max(grey - random.nextInt(12), 0)).getRGB());
        }
        PerceptualComparer.Thresholds map = PerceptualComparer.INSTANCE.thresholds(a, b);
        for (int step : new int[] {0, 1, 10, 30, 100, 200, 1000}) {
            ImageComparer.Difference direct = ImageComparer.perceptual().compare(a, b, step / 1000.0);
            for (int y = 0; y < 60; y++) for (int x = 0; x < 60; x++) {
                int rgb = map.image().getRGB(x, y) & 0xFFFFFF;
                int expected = direct.diffImage().getRGB(x, y);
                boolean marked = expected == PerceptualComparer.DIFFERENT || expected == PerceptualComparer.ANTIALIASED;
                assertEquals(marked, rgb >> 8 > step);
                if (marked) assertEquals(expected == PerceptualComparer.ANTIALIASED, (rgb & 0xFF) == 1);
            }
        }
    }

    String report() throws Exception {
        return Files.readString(tmp.resolve("out/report.html"));
    }

    @Test
    void changedPixelsAreGroupedIntoRegions() {
        BufferedImage a = solid(200, 200, Color.WHITE), b = solid(200, 200, Color.WHITE);
        Graphics2D g = b.createGraphics();
        g.setColor(Color.BLACK);
        g.fillRect(10, 10, 40, 20);
        g.fillRect(54, 10, 10, 20); // close enough to belong to the first change
        g.fillRect(150, 150, 6, 6);
        g.dispose();
        DiffRegions.Regions r = DiffRegions.find(ImageComparer.perceptual().compare(a, b, 0.1).diffImage());
        assertEquals(2, r.total());
        assertEquals(new DiffRegions.Box(6, 6, 62, 28, 1000), r.boxes().get(0));
        assertEquals(new DiffRegions.Box(146, 146, 14, 14, 36), r.boxes().get(1));
    }

    @Test
    void onlyTheLargestRegionsAreKept() {
        BufferedImage diff = solid(800, 800, Color.WHITE);
        for (int y = 0; y < 5; y++) for (int x = 0; x < 6; x++) diff.setRGB(x * 100, y * 100, Color.RED.getRGB());
        DiffRegions.Regions r = DiffRegions.find(diff);
        assertEquals(30, r.total());
        assertEquals(DiffRegions.LIMIT, r.boxes().size());
    }

    @Test
    void reportListsFailuresAndForgetsThemWhenTheyPass() throws Exception {
        VisualEngine engine = engine(VisualConfig.Update.OFF, true, 0);
        engine(VisualConfig.Update.MISSING, true, 0).compare("p/r", white(), VisualOptions.defaults(), ENV, "");
        engine.compare("p/r", solid(10, 10, Color.BLACK), VisualOptions.defaults(), ENV, "");
        assertTrue(report().contains("\"name\":\"p/r\",\"status\":\"MISMATCH\""));
        engine.compare("p/r", white(), VisualOptions.defaults(), ENV, "");
        assertTrue(report().contains("\"items\":[]"));
    }

    @Test
    void newBaselineIsShownInTheReport() throws Exception {
        VisualResult r = engine(VisualConfig.Update.MISSING, true, 0).compare("n", white(), VisualOptions.defaults(), ENV, "");
        assertTrue(Files.exists(r.actual()));
        // the image itself is in the page, so the file can be shared on its own
        assertTrue(report().contains("data:image/png;base64," + Base64.getEncoder().encodeToString(Files.readAllBytes(r.actual()))));
    }

    @Test
    void reportTextCannotCloseTheScriptElement() throws Exception {
        engine(VisualConfig.Update.OFF, true, 0).compare("m", white(), VisualOptions.defaults(), ENV, "");
        assertEquals("\"\\u003c/script>\\u000a\\\"\"", VisualReport.json("</script>\n\""));
        assertEquals(2, report().split("</script>", -1).length - 1);
    }

    @Test
    void whiteExtraHeightIsStillASizeChange() throws Exception {
        engine(VisualConfig.Update.MISSING, true, 0).compare("h", white(), VisualOptions.defaults(), ENV, "");
        engine(VisualConfig.Update.OFF, true, 0).compare("h", solid(10, 14, Color.WHITE), VisualOptions.defaults(), ENV, "");
        assertTrue(report().contains("\"status\":\"SIZE_MISMATCH\""));
        assertTrue(report().contains("\"h\":14") && report().contains("\"h\":10"));
    }
}
