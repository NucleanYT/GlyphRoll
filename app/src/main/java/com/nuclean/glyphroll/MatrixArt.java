package com.nuclean.glyphroll;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws the rickroll animation for the 13x13 Glyph Matrix on Phone (4a) Pro.
 * Pure Java (no Android code), so it can be tested on a computer.
 *
 * A frame is an int[169]: row by row, one brightness value per LED.
 * Only 137 of the 169 spots have a real LED (a circle); the rest are ignored.
 */
public final class MatrixArt {

    public static final int SIZE = 13;

    /**
     * Full brightness for raw frames. Nothing's docs say 0-255, but the stock
     * toys send much higher values; 2047 matches them. Lower this if it's too bright.
     */
    public static final int FULL = 2047;

    /** Text sits on rows 4-8 (5 pixels tall, centred). */
    private static final int TEXT_TOP = 4;

    /** Pixel font: 5 rows per letter, '#' = LED on. Letters can be 1-4 wide. */
    private static final Map<Character, String[]> FONT = new HashMap<>();

    static {
        FONT.put('A', new String[]{".#.", "#.#", "###", "#.#", "#.#"});
        FONT.put('C', new String[]{".##", "#..", "#..", "#..", ".##"});
        FONT.put('D', new String[]{"##.", "#.#", "#.#", "#.#", "##."});
        FONT.put('E', new String[]{"###", "#..", "##.", "#..", "###"});
        FONT.put('G', new String[]{".###", "#...", "#.##", "#..#", ".##."});
        FONT.put('I', new String[]{"###", ".#.", ".#.", ".#.", "###"});
        FONT.put('K', new String[]{"#..#", "#.#.", "##..", "#.#.", "#..#"});
        FONT.put('L', new String[]{"#..", "#..", "#..", "#..", "###"});
        FONT.put('N', new String[]{"#..#", "##.#", "#.##", "#..#", "#..#"});
        FONT.put('O', new String[]{".##.", "#..#", "#..#", "#..#", ".##."});
        FONT.put('P', new String[]{"##.", "#.#", "##.", "#..", "#.."});
        FONT.put('R', new String[]{"##.", "#.#", "##.", "#.#", "#.#"});
        FONT.put('U', new String[]{"#.#", "#.#", "#.#", "#.#", "###"});
        FONT.put('V', new String[]{"#.#", "#.#", "#.#", "#.#", ".#."});
        FONT.put('Y', new String[]{"#.#", "#.#", ".#.", ".#.", ".#."});
        FONT.put('B', new String[]{"##.", "#.#", "##.", "#.#", "##."});
        FONT.put('F', new String[]{"###", "#..", "##.", "#..", "#.."});
        FONT.put('H', new String[]{"#.#", "#.#", "###", "#.#", "#.#"});
        FONT.put('J', new String[]{"..#", "..#", "..#", "#.#", ".#."});
        FONT.put('M', new String[]{"#...#", "##.##", "#.#.#", "#...#", "#...#"});
        FONT.put('Q', new String[]{".##.", "#..#", "#..#", "#.#.", ".#.#"});
        FONT.put('S', new String[]{".##", "#..", ".#.", "..#", "##."});
        FONT.put('T', new String[]{"###", ".#.", ".#.", ".#.", ".#."});
        FONT.put('W', new String[]{"#...#", "#...#", "#.#.#", "##.##", "#...#"});
        FONT.put('X', new String[]{"#.#", "#.#", ".#.", "#.#", "#.#"});
        FONT.put('Z', new String[]{"###", "..#", ".#.", "#..", "###"});
        FONT.put('!', new String[]{"#", "#", "#", ".", "#"});
        FONT.put('?', new String[]{"##.", "..#", ".#.", "...", ".#."});
        FONT.put('.', new String[]{".", ".", ".", ".", "#"});
        FONT.put(' ', new String[]{"..", "..", "..", "..", ".."});
    }

    /** True where a real LED exists (the 137-LED circle). */
    public static boolean isLed(int x, int y) {
        int dx = x - 6, dy = y - 6;
        return dx * dx + dy * dy <= 41;
    }

    // ---------------------------------------------------------------------

    /** Scrolling text with a "comet" running around the edge. */
    public static final class Animator {
        private final boolean[][] strip; // [column][row] of the whole message
        private final int[] ring;        // edge LEDs in clockwise order (index = y*13+x)
        private final boolean flashIntro;

        /** Number of frames the attention-grabbing flash intro lasts. */
        public static final int INTRO_FRAMES = 12;

        public Animator(String text, boolean flashIntro) {
            this.strip = buildStrip(text);
            this.ring = buildRing();
            this.flashIntro = flashIntro;
        }

        /** Frames in one full loop of the scrolling text. */
        public int loopLength() {
            return strip.length;
        }

        /** Returns the frame for animation step {@code tick} (0, 1, 2, ...). */
        public int[] frame(int tick) {
            int[] f = new int[SIZE * SIZE];

            if (flashIntro && tick < INTRO_FRAMES) {
                // Blink the whole circle: on, off, on, off...
                if ((tick / 2) % 2 == 0) {
                    for (int y = 0; y < SIZE; y++)
                        for (int x = 0; x < SIZE; x++)
                            if (isLed(x, y)) f[y * SIZE + x] = FULL;
                }
                return f;
            }
            int t = flashIntro ? tick - INTRO_FRAMES : tick;

            // Comet around the edge (head + fading tail), hidden behind the text band
            int tail = 5;
            for (int i = 0; i < tail; i++) {
                int idx = ring[Math.floorMod(t - i, ring.length)];
                int y = idx / SIZE;
                if (y >= TEXT_TOP - 1 && y <= TEXT_TOP + 5) continue;
                int b = FULL * (tail - i) / tail / 2; // comet is dimmer than the text
                f[idx] = Math.max(f[idx], b);
            }

            // Scrolling text: column (t + x) of the message shows at screen column x
            for (int x = 0; x < SIZE; x++) {
                boolean[] col = strip[Math.floorMod(t + x, strip.length)];
                for (int r = 0; r < 5; r++) {
                    if (col[r]) f[(TEXT_TOP + r) * SIZE + x] = FULL;
                }
            }

            // Make sure nothing is sent to spots with no LED
            for (int y = 0; y < SIZE; y++)
                for (int x = 0; x < SIZE; x++)
                    if (!isLed(x, y)) f[y * SIZE + x] = 0;
            return f;
        }

        private static boolean[][] buildStrip(String text) {
            List<boolean[]> cols = new ArrayList<>();
            // Blank lead-in so the text scrolls in from the right edge
            for (int i = 0; i < SIZE; i++) cols.add(new boolean[5]);
            for (char ch : text.toUpperCase().toCharArray()) {
                String[] g = FONT.getOrDefault(ch, FONT.get(' '));
                int w = g[0].length();
                for (int cx = 0; cx < w; cx++) {
                    boolean[] col = new boolean[5];
                    for (int r = 0; r < 5; r++) col[r] = g[r].charAt(cx) == '#';
                    cols.add(col);
                }
                cols.add(new boolean[5]); // 1-pixel gap between letters
            }
            return cols.toArray(new boolean[0][]);
        }

        private static int[] buildRing() {
            List<int[]> pts = new ArrayList<>();
            for (int y = 0; y < SIZE; y++)
                for (int x = 0; x < SIZE; x++) {
                    int dx = x - 6, dy = y - 6, d2 = dx * dx + dy * dy;
                    if (d2 > 25 && d2 <= 41) pts.add(new int[]{x, y});
                }
            // Sort clockwise starting from the top
            pts.sort((a, b) -> Double.compare(angle(a), angle(b)));
            int[] out = new int[pts.size()];
            for (int i = 0; i < out.length; i++) out[i] = pts.get(i)[1] * SIZE + pts.get(i)[0];
            return out;
        }

        private static double angle(int[] p) {
            double a = Math.atan2(p[0] - 6, -(p[1] - 6)); // 0 at top, clockwise
            return a < 0 ? a + 2 * Math.PI : a;
        }
    }

    // ---------------------------------------------------------------------

    /**
     * Shrinks a small square ARGB image (e.g. a screenshot of the video) to a
     * 13x13 matrix frame. Contrast is stretched per frame so faces/shapes stay
     * visible on the LEDs; very dark frames stay dark.
     */
    public static int[] fromImage(int[] argb, int w, int h) {
        float[] lum = new float[SIZE * SIZE];
        for (int cy = 0; cy < SIZE; cy++) {
            int y0 = cy * h / SIZE, y1 = Math.max(y0 + 1, (cy + 1) * h / SIZE);
            for (int cx = 0; cx < SIZE; cx++) {
                int x0 = cx * w / SIZE, x1 = Math.max(x0 + 1, (cx + 1) * w / SIZE);
                float sum = 0;
                int n = 0;
                for (int y = y0; y < y1; y++)
                    for (int x = x0; x < x1; x++) {
                        int c = argb[y * w + x];
                        int r = (c >> 16) & 0xFF, g = (c >> 8) & 0xFF, b = c & 0xFF;
                        sum += 0.299f * r + 0.587f * g + 0.114f * b;
                        n++;
                    }
                lum[cy * SIZE + cx] = sum / n;
            }
        }

        float min = 255, max = 0;
        for (int y = 0; y < SIZE; y++)
            for (int x = 0; x < SIZE; x++)
                if (isLed(x, y)) {
                    float l = lum[y * SIZE + x];
                    min = Math.min(min, l);
                    max = Math.max(max, l);
                }
        boolean stretch = max - min >= 24; // flat/dark frames aren't stretched

        int[] out = new int[SIZE * SIZE];
        for (int y = 0; y < SIZE; y++)
            for (int x = 0; x < SIZE; x++) {
                if (!isLed(x, y)) continue;
                float l = lum[y * SIZE + x];
                float v = stretch ? (l - min) / (max - min) : l / 255f;
                v = (float) Math.pow(v, 1.6); // LEDs look brighter than screens
                int b = Math.round(v * FULL);
                out[y * SIZE + x] = b < FULL / 25 ? 0 : b; // cut faint noise
            }
        return out;
    }

    /** True if every LED in the frame is off. */
    public static boolean isBlank(int[] frame) {
        for (int v : frame) if (v != 0) return false;
        return true;
    }

    /** Text-art preview of a frame (handy for testing on a computer). */
    public static String preview(int[] f) {
        StringBuilder sb = new StringBuilder();
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int v = f[y * SIZE + x];
                sb.append(!isLed(x, y) ? "  " : v >= FULL * 2 / 3 ? "##" : v >= FULL / 4 ? "++" : v > 0 ? "--" : ". ");
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private MatrixArt() {}

    /** Quick test: prints a few frames. */
    public static void main(String[] args) {
        Animator a = new Animator("NEVER GONNA GIVE YOU UP", true);
        int[] ticks = args.length > 0
                ? Arrays.stream(args).mapToInt(Integer::parseInt).toArray()
                : new int[]{0, 2, 20, 26, 32};
        for (int t : ticks) {
            System.out.println("tick " + t);
            System.out.println(preview(a.frame(t)));
        }
    }
}
