package io.github.wadahiro.keycloak.testframework.visual;

import java.awt.image.BufferedImage;

/** What the report shows beyond the public {@link VisualResult}. Sizes are null when there is no such image. */
record ReportDetail(String runtime, Size expected, Size actual, DiffRegions.Regions regions, double allowedPercent,
        double tolerance, String comparer, String recordedEnvironment, String currentEnvironment, long pixels,
        PerceptualComparer.Thresholds thresholds) {

    record Size(int width, int height) {
        static Size of(BufferedImage image) { return new Size(image.getWidth(), image.getHeight()); }
    }

    static ReportDetail of(String runtime) {
        return new ReportDetail(runtime, null, null, DiffRegions.Regions.NONE, 0, 0, "", "", "", 0, null);
    }

    /** A check with the captured image only. */
    static ReportDetail single(String runtime, BufferedImage actual, String recordedEnvironment, String currentEnvironment) {
        return new ReportDetail(runtime, null, Size.of(actual), DiffRegions.Regions.NONE, 0, 0, "", recordedEnvironment, currentEnvironment,
                0, null);
    }
}
