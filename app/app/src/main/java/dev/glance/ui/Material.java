package dev.glance.ui;

import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;

/**
 * iPad-style frosted material without runtime blur. The wallpaper is static between renders, so a
 * 1/10-scale box-blurred copy is made once per render (~10 ms, off the UI thread). Each widget samples
 * the part of that blur that sits behind it on screen (a BitmapShader, upscaled with filtering), then a
 * dark tint and a hairline edge. Per frame it costs one textured rounded rect: free on the Mali-400.
 */
public final class Material {
    private Material() {}
    static final int SCALE = 10;
    private static Bitmap blurLand, blurPort;
    private static int version;
    public static int version() { return version; }

    /** Called with each new wallpaper render (any thread). */
    public static void update(Bitmap wallpaper) {
        Bitmap b = blur(wallpaper);
        synchronized (Material.class) {
            if (wallpaper.getWidth() > wallpaper.getHeight()) blurLand = b; else blurPort = b;
            version++;
        }
    }
    static synchronized Bitmap current(int w, int h) { return w > h ? blurLand : blurPort; }

    static Bitmap blur(Bitmap src) {
        int w = Math.max(8, src.getWidth() / SCALE), h = Math.max(8, src.getHeight() / SCALE);
        Bitmap small = Bitmap.createScaledBitmap(src, w, h, true);
        int[] px = new int[w * h]; small.getPixels(px, 0, w, 0, 0, w, h);
        int[] tmp = new int[w * h];
        for (int pass = 0; pass < 3; pass++) { box(px, tmp, w, h, 3, true); box(tmp, px, w, h, 3, false); }
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        out.setPixels(px, 0, w, 0, 0, w, h);
        small.recycle();
        return out;
    }
    /** One separable box-blur pass (horizontal or vertical), radius r, edge-clamped. */
    private static void box(int[] in, int[] out, int w, int h, int r, boolean horiz) {
        int n = horiz ? w : h, lines = horiz ? h : w, div = 2 * r + 1;
        for (int l = 0; l < lines; l++) {
            int sr = 0, sg = 0, sb = 0;
            for (int i = -r; i <= r; i++) { int c = in[idx(Math.max(0, Math.min(n - 1, i)), l, w, horiz)]; sr += (c >> 16) & 255; sg += (c >> 8) & 255; sb += c & 255; }
            for (int i = 0; i < n; i++) {
                out[idx(i, l, w, horiz)] = 0xFF000000 | ((sr / div) << 16) | ((sg / div) << 8) | (sb / div);
                int a = in[idx(Math.min(n - 1, i + r + 1), l, w, horiz)], b = in[idx(Math.max(0, i - r), l, w, horiz)];
                sr += ((a >> 16) & 255) - ((b >> 16) & 255); sg += ((a >> 8) & 255) - ((b >> 8) & 255); sb += (a & 255) - (b & 255);
            }
        }
    }
    private static int idx(int i, int l, int w, boolean horiz) { return horiz ? l * w + i : i * w + l; }

    /** The widget background: wallpaper blur behind the view + tint + hairline edge. */
    public static class Plate extends Drawable {
        private final float radius; private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF(); private final Matrix m = new Matrix(); private final int[] loc = new int[2];
        private Bitmap shaderFor; private BitmapShader shader; private boolean pressed;
        public Plate(float radius) { this.radius = radius; edge.setStyle(Paint.Style.STROKE); edge.setStrokeWidth(1); edge.setColor(0x24FFFFFF); }
        public void setPressed(boolean p) { pressed = p; invalidateSelf(); }
        @Override protected void onBoundsChange(Rect b) { r.set(b.left + .5f, b.top + .5f, b.right - .5f, b.bottom - .5f); }
        @Override public void draw(Canvas c) {
            View v = getCallback() instanceof View ? (View) getCallback() : null;
            Bitmap blur = v == null || Theme.red ? null : current(v.getRootView().getWidth(), v.getRootView().getHeight());
            if (blur != null) {
                if (blur != shaderFor) { shaderFor = blur; shader = new BitmapShader(blur, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP); }
                v.getLocationInWindow(loc);
                m.setScale(SCALE, SCALE); m.postTranslate(-loc[0], -loc[1]);   // location includes the pager slide, so the blur stays glued to the wallpaper
                shader.setLocalMatrix(m);
                fill.setShader(shader); fill.setColor(0xFFFFFFFF);
                c.drawRoundRect(r, radius, radius, fill);
                fill.setShader(null); fill.setColor(pressed ? 0x40000000 : 0x5C000000);   // systemThinMaterialDark-ish
                c.drawRoundRect(r, radius, radius, fill);
                fill.setColor(0x10FFFFFF); c.drawRoundRect(r, radius, radius, fill);
            } else {
                fill.setShader(null); fill.setColor(pressed ? 0xFF2A2A2E : 0xFF1C1C1E);
                c.drawRoundRect(r, radius, radius, fill);
                // The blurred wallpaper isn't ready yet: look again shortly (self-heals any missed refresh).
                if (v != null && !Theme.red) v.postInvalidateDelayed(500);
            }
            c.drawRoundRect(r, radius, radius, edge);
        }
        @Override public void setAlpha(int a) {} @Override public void setColorFilter(ColorFilter cf) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
