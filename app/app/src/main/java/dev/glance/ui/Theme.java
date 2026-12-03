package dev.glance.ui;

import android.graphics.Typeface;
import android.view.animation.Interpolator;

/** Design tokens. The only place raw colours, sizes and durations live (docs/DESIGN.md). */
public final class Theme {
    private Theme() {}

    // Colour
    public static final int BG = 0xFF050608;
    public static final int TEXT = 0xFFF4F3F7;
    public static final int TEXT_2 = 0x9EF4F3F7;   // 62%
    public static final int TEXT_3 = 0x61F4F3F7;   // 38%
    public static final int GLASS = 0x0FFFFFFF;    // 6% white over…
    public static final int GLASS_BASE = 0x8C05070C; // …a 55% smoked base
    public static final int GLASS_EDGE = 0x1AFFFFFF;  // 10%
    public static final int GLASS_TOP = 0x29FFFFFF;   // 16%
    public static final int GLASS_PRESSED = 0x1FFFFFFF;
    public static final int SCRIM = 0xB8000000;
    public static final int NIGHT = 0xFFFF9A4D;
    public static final int GOOD = 0xFF4BE38A;
    public static final int WARN = 0xFFFFB547;

    // ---- Night mode (from 9 PM): everything rendered in red on black, like a watch's night face. ----
    public static boolean red;
    public static final int NIGHT_MODE_START = 21 * 60;
    private static android.graphics.Paint redPaint;
    /** Layer paint that maps any colour to red by its brightness (white → red, black stays black). */
    public static android.graphics.Paint redPaint() {
        if (redPaint == null) {
            float lr = .2126f, lg = .7152f, lb = .0722f, k = 1.55f;   // >1 lifts secondary text; white clips to pure red
            android.graphics.ColorMatrix m = new android.graphics.ColorMatrix(new float[]{
                    lr * k, lg * k, lb * k, 0, 0,
                    lr * .07f, lg * .07f, lb * .07f, 0, 0,
                    lr * .04f, lg * .04f, lb * .04f, 0, 0,
                    0, 0, 0, 1.7f, 0});   // secondary text is translucent white: make it more opaque so it stays legible in red
            redPaint = new android.graphics.Paint();
            redPaint.setColorFilter(new android.graphics.ColorMatrixColorFilter(m));
        }
        return redPaint;
    }
    public static android.graphics.Paint layerPaint() { return red ? redPaint() : null; }

    /** UV index level colours (WHO bands): low, moderate, high, very high, extreme. */
    public static int uv(int v) {
        if (v < 3) return GOOD; if (v < 6) return 0xFFFFD84D; if (v < 8) return 0xFFFFA24D; if (v < 11) return 0xFFFF5E5E; return 0xFFC77DFF;
    }

    /** Phase palettes: blob A, blob B, accent. */
    public static int[] palette(String phase) {
        if ("morning".equals(phase)) return new int[]{0xFFFF8A5C, 0xFF7A5CFF, 0xFFFFB08A};
        if ("gym".equals(phase)) return new int[]{0xFFFF2D55, 0xFFFF7A1A, 0xFFFF6A3D};
        if ("evening".equals(phase)) return new int[]{0xFF8A4DFF, 0xFFFF4D8D, 0xFFC59BFF};
        if ("night".equals(phase)) return new int[]{0xFF3A1C08, 0xFF120A04, 0xFFFF9A4D};
        return new int[]{0xFF2E8BFF, 0xFF22D3B6, 0xFF6CC4FF}; // day
    }

    // Layout
    public static final int MARGIN = 56;
    public static final int GUTTER = 48;
    public static final int LEFT_W = 600;
    public static final int RIGHT_W = 520;
    public static final int RADIUS_CARD = 28;
    public static final int RADIUS_ART = 20;
    public static final int TOUCH = 64;

    // Type sizes (px; the frame is 160 dpi so 1 dp = 1 px)
    public static final float CLOCK = 208, DISPLAY = 56, TITLE = 34, BODY = 22, META = 18, LABEL = 14;

    // Inter (closest free match to SF Pro); Roboto fallbacks if the assets are missing.
    private static Typeface display, displayReg, regular, medium, semibold;
    public static void init(android.content.res.AssetManager am) {
        try {
            display = Typeface.createFromAsset(am, "fonts/InterDisplay-SemiBold.ttf");
            displayReg = Typeface.createFromAsset(am, "fonts/InterDisplay-Regular.ttf");
            regular = Typeface.createFromAsset(am, "fonts/Inter-Regular.ttf");
            medium = Typeface.createFromAsset(am, "fonts/Inter-Medium.ttf");
            semibold = Typeface.createFromAsset(am, "fonts/Inter-SemiBold.ttf");
        } catch (Exception ignored) {}
    }
    private static Typeface or(Typeface t, String fallback) { return t != null ? t : Typeface.create(fallback, Typeface.NORMAL); }
    /** Big clock: Inter Display SemiBold, like the iPad lock screen. */
    public static Typeface thin() { return or(display, "sans-serif-thin"); }
    /** Large numerals and titles. */
    public static Typeface light() { return or(displayReg, "sans-serif-light"); }
    public static Typeface regular() { return or(regular, "sans-serif"); }
    public static Typeface medium() { return or(medium, "sans-serif-medium"); }
    public static Typeface semibold() { return or(semibold, "sans-serif-medium"); }

    // Motion
    public static final long T_PRESS = 120, T_FAST = 240, T_BASE = 420, T_SLOW = 900, STAGGER = 60;
    public static final Interpolator EASE = new CubicBezier(0.2f, 0.8f, 0.2f, 1f);
    public static final Interpolator EASE_INOUT = new CubicBezier(0.45f, 0f, 0.25f, 1f);

    public static int mix(int a, int b, float t) {
        int r = 0; for (int s = 0; s < 32; s += 8) { int x = (a >>> s) & 255, y = (b >>> s) & 255; r |= (Math.round(x + (y - x) * t) & 255) << s; } return r;
    }
    public static int alpha(int color, float a) { return (Math.round(((color >>> 24) & 0xFF) * a) << 24) | (color & 0xFFFFFF); }

    /** CSS-style cubic-bezier easing (PathInterpolator needs API 21). Lookup table for speed. */
    public static final class CubicBezier implements Interpolator {
        private final float[] table = new float[257];
        public CubicBezier(float x1, float y1, float x2, float y2) {
            for (int i = 0; i <= 256; i++) {
                float x = i / 256f, t = x;
                for (int k = 0; k < 8; k++) { // Newton-Raphson on x(t)
                    float cx = bez(t, x1, x2) - x, d = dbez(t, x1, x2);
                    if (Math.abs(cx) < 1e-5f || d == 0) break;
                    t -= cx / d; t = Math.max(0, Math.min(1, t));
                }
                table[i] = bez(t, y1, y2);
            }
        }
        private static float bez(float t, float a, float b) { float u = 1 - t; return 3 * u * u * t * a + 3 * u * t * t * b + t * t * t; }
        private static float dbez(float t, float a, float b) { float u = 1 - t; return 3 * u * u * a + 6 * u * t * (b - a) + 3 * t * t * (1 - b); }
        @Override public float getInterpolation(float x) {
            if (x <= 0) return 0; if (x >= 1) return 1;
            float f = x * 256; int i = (int) f; float r = f - i;
            return table[i] + (table[Math.min(256, i + 1)] - table[i]) * r;
        }
    }
}
