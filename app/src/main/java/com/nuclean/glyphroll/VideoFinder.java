package com.nuclean.glyphroll;

/**
 * Finds the video on a full-screen capture and turns it into a 13x13 Glyph frame.
 * Pure Java (no Android code), so it can be tested on a computer.
 *
 * The app's background is black, so the video is the big non-black box on
 * screen. That works whether the phone is in portrait or landscape (in
 * landscape the capture is letterboxed with black bars, which are ignored).
 */
public final class VideoFinder {

    /** Pixels darker than this count as "black background". */
    private static final int DARK = 28;

    // Smoothed video box (so it doesn't jump around in dark scenes)
    private float left, top, right, bottom;
    private boolean found = false;

    private int[] colCount = new int[0];
    private int[] crop = new int[0];

    /** @param px full capture, ARGB, row by row; w/h its size. */
    public int[] process(int[] px, int w, int h) {
        // 1) Bounding box of everything that isn't black
        if (colCount.length != w) colCount = new int[w];
        java.util.Arrays.fill(colCount, 0);
        int minRow = Math.max(2, w / 50), minCol = Math.max(2, h / 50);
        int y0 = -1, y1 = -1;
        for (int y = 0; y < h; y++) {
            int rowCount = 0, base = y * w;
            for (int x = 0; x < w; x++) {
                if (luma(px[base + x]) > DARK) {
                    rowCount++;
                    colCount[x]++;
                }
            }
            if (rowCount >= minRow) {
                if (y0 < 0) y0 = y;
                y1 = y;
            }
        }
        int x0 = -1, x1 = -1;
        for (int x = 0; x < w; x++) {
            if (colCount[x] >= minCol) {
                if (x0 < 0) x0 = x;
                x1 = x;
            }
        }

        // 2) Smooth it: grow fast, shrink slowly (dark scenes make the box shrink)
        if (y0 >= 0 && x0 >= 0) {
            float area = (float) (x1 - x0 + 1) * (y1 - y0 + 1);
            if (area >= 0.04f * w * h) {
                if (!found) {
                    left = x0; top = y0; right = x1; bottom = y1;
                    found = true;
                } else {
                    left = ease(left, x0, x0 < left);
                    top = ease(top, y0, y0 < top);
                    right = ease(right, x1, x1 > right);
                    bottom = ease(bottom, y1, y1 > bottom);
                }
            }
        }
        if (!found) return new int[MatrixArt.SIZE * MatrixArt.SIZE];

        // 3) Square from the middle of the video, shrunk to 13x13
        float bw = right - left + 1, bh = bottom - top + 1;
        int side = Math.max(MatrixArt.SIZE, Math.round(Math.min(bw, bh)));
        side = Math.min(side, Math.min(w, h));
        int cx = Math.round((left + right) / 2f), cy = Math.round((top + bottom) / 2f);
        int sx = clamp(cx - side / 2, 0, w - side);
        int sy = clamp(cy - side / 2, 0, h - side);

        if (crop.length != side * side) crop = new int[side * side];
        for (int y = 0; y < side; y++)
            System.arraycopy(px, (sy + y) * w + sx, crop, y * side, side);
        return MatrixArt.fromImage(crop, side, side);
    }

    /** Forget the video position (e.g. after the screen rotates). */
    public void reset() {
        found = false;
    }

    private static float ease(float cur, float target, boolean growing) {
        return cur + (target - cur) * (growing ? 0.35f : 0.05f);
    }

    private static int luma(int c) {
        return (((c >> 16) & 0xFF) * 77 + ((c >> 8) & 0xFF) * 150 + (c & 0xFF) * 29) >> 8;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
