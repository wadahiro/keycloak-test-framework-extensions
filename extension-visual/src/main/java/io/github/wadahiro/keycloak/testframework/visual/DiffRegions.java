package io.github.wadahiro.keycloak.testframework.visual;

import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Groups the pixels a diff image marks as different into a few boxes, so the report can point at what changed. */
final class DiffRegions {
    private static final int CELL = 8;
    private static final int PADDING = 4;
    static final int LIMIT = 20;

    record Box(int x, int y, int w, int h, long pixels) {}

    /** The largest boxes, biggest area first, and how many there were before the limit. */
    record Regions(List<Box> boxes, int total) {
        static final Regions NONE = new Regions(List.of(), 0);
    }

    private DiffRegions() {}

    /** Reads the {@link PerceptualComparer#DIFFERENT} pixels; other comparers mark differences in their own way. */
    static Regions find(BufferedImage diff) {
        int width = diff.getWidth(), height = diff.getHeight();
        int cols = (width + CELL - 1) / CELL, rows = (height + CELL - 1) / CELL;
        // per cell: min x, min y, max x, max y of the marked pixels, and their number
        int[][] cells = new int[cols * rows][];
        int[] line = new int[width];
        for (int y = 0; y < height; y++) {
            diff.getRGB(0, y, width, 1, line, 0, width);
            for (int x = 0; x < width; x++) {
                if (line[x] != PerceptualComparer.DIFFERENT) continue;
                int i = (y / CELL) * cols + x / CELL;
                int[] c = cells[i];
                if (c == null) cells[i] = c = new int[] {x, y, x, y, 0};
                c[0] = Math.min(c[0], x);
                c[2] = Math.max(c[2], x);
                c[3] = y;
                c[4]++;
            }
        }
        // grow by one cell, so that the letters of one word end up in one box
        boolean[] grown = new boolean[cols * rows];
        for (int i = 0; i < cells.length; i++) {
            if (cells[i] == null) continue;
            for (int y = Math.max(i / cols - 1, 0); y <= Math.min(i / cols + 1, rows - 1); y++) {
                for (int x = Math.max(i % cols - 1, 0); x <= Math.min(i % cols + 1, cols - 1); x++) grown[y * cols + x] = true;
            }
        }
        List<Box> boxes = new ArrayList<>();
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        for (int start = 0; start < grown.length; start++) {
            if (!grown[start]) continue;
            grown[start] = false;
            queue.add(start);
            int minX = width, minY = height, maxX = -1, maxY = -1;
            long pixels = 0;
            while (!queue.isEmpty()) {
                int i = queue.poll();
                int[] c = cells[i];
                if (c != null) {
                    minX = Math.min(minX, c[0]);
                    minY = Math.min(minY, c[1]);
                    maxX = Math.max(maxX, c[2]);
                    maxY = Math.max(maxY, c[3]);
                    pixels += c[4];
                }
                for (int y = Math.max(i / cols - 1, 0); y <= Math.min(i / cols + 1, rows - 1); y++) {
                    for (int x = Math.max(i % cols - 1, 0); x <= Math.min(i % cols + 1, cols - 1); x++) {
                        if (grown[y * cols + x]) {
                            grown[y * cols + x] = false;
                            queue.add(y * cols + x);
                        }
                    }
                }
            }
            int x = Math.max(minX - PADDING, 0), y = Math.max(minY - PADDING, 0);
            boxes.add(new Box(x, y, Math.min(maxX + 1 + PADDING, width) - x, Math.min(maxY + 1 + PADDING, height) - y, pixels));
        }
        merge(boxes);
        boxes.sort(Comparator.comparingLong((Box b) -> (long) b.w() * b.h()).reversed().thenComparingInt(Box::y).thenComparingInt(Box::x));
        return new Regions(List.copyOf(boxes.subList(0, Math.min(boxes.size(), LIMIT))), boxes.size());
    }

    /** Joins overlapping boxes, for example a change inside the ring of another one. */
    private static void merge(List<Box> boxes) {
        boolean merged = true;
        while (merged) {
            merged = false;
            for (int i = 0; i < boxes.size(); i++) {
                for (int j = boxes.size() - 1; j > i; j--) {
                    Box a = boxes.get(i), b = boxes.get(j);
                    if (a.x() < b.x() + b.w() && b.x() < a.x() + a.w() && a.y() < b.y() + b.h() && b.y() < a.y() + a.h()) {
                        int x = Math.min(a.x(), b.x()), y = Math.min(a.y(), b.y());
                        boxes.set(i, new Box(x, y, Math.max(a.x() + a.w(), b.x() + b.w()) - x,
                                Math.max(a.y() + a.h(), b.y() + b.h()) - y, a.pixels() + b.pixels()));
                        boxes.remove(j);
                        merged = true;
                    }
                }
            }
        }
    }
}
