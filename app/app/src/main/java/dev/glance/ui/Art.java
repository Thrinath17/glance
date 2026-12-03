package dev.glance.ui;

import android.graphics.*;
import android.widget.ImageView;
import dev.glance.data.Images;

/** Album art, or a generated gradient cover (seeded by the title) when there is none. */
public final class Art {
    private Art() {}
    public static void load(Images images, String url, final String seed, final ImageView into, final int px) {
        // Real artwork only: no generated covers.
        if (url == null || url.isEmpty() || "null".equals(url)) { into.setImageBitmap(null); return; }
        images.load(url, px, px, into::setImageBitmap);
    }
    public static Bitmap cover(String seed, int px) {
        int h = seed == null ? 0 : seed.hashCode();
        float hue = (h & 0xFFFF) % 360;
        int a = Color.HSVToColor(new float[]{hue, .62f, .92f}), b = Color.HSVToColor(new float[]{(hue + 48) % 360, .70f, .55f});
        Bitmap bm = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setDither(true);
        p.setShader(new LinearGradient(0, 0, px, px, a, b, Shader.TileMode.CLAMP)); c.drawRect(0, 0, px, px, p);
        p.setShader(new RadialGradient(px * .75f, px * .2f, px * .7f, 0x55FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)); c.drawRect(0, 0, px, px, p);
        Icons.draw(c, "music", px * .32f, px * .32f, px * .36f, 0xCCFFFFFF);
        return bm;
    }
}
