package dev.glance.ui;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Frosted-glass card: translucent fill, 1px edge, brighter top highlight. No blur (cheap on Mali-400). */
public class GlassDrawable extends Drawable {
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final float radius;
    private int fillColor = Theme.GLASS;
    private int tint = 0;
    private Shader tintShader;

    public GlassDrawable(float radius) {
        this.radius = radius;
        edge.setStyle(Paint.Style.STROKE); edge.setStrokeWidth(1f);
    }
    public void setPressed(boolean p) { fillColor = p ? Theme.GLASS_PRESSED : Theme.GLASS; invalidateSelf(); }
    /** Optional accent wash (e.g. gym hero), 0 for none. */
    public void setTint(int argb) { if (argb != tint) { tint = argb; tintShader = null; invalidateSelf(); } }

    @Override protected void onBoundsChange(Rect b) {
        r.set(b.left + .5f, b.top + .5f, b.right - .5f, b.bottom - .5f); tintShader = null;
        edge.setShader(new LinearGradient(0, b.top, 0, b.bottom, new int[]{Theme.GLASS_TOP, Theme.GLASS_EDGE, 0x0DFFFFFF}, new float[]{0, .35f, 1}, Shader.TileMode.CLAMP));
    }
    @Override public void draw(Canvas c) {
        // Dark glass: a smoked base keeps white text readable over the bright day side of the Earth.
        fill.setShader(null); fill.setColor(Theme.GLASS_BASE);
        c.drawRoundRect(r, radius, radius, fill);
        fill.setColor(fillColor);
        c.drawRoundRect(r, radius, radius, fill);
        if (tint != 0) {
            if (tintShader == null) tintShader = new LinearGradient(r.left, r.top, r.right, r.bottom, Theme.alpha(tint, .38f), Theme.alpha(tint, .06f), Shader.TileMode.CLAMP);
            fill.setShader(tintShader);
            c.drawRoundRect(r, radius, radius, fill);
        }
        c.drawRoundRect(r, radius, radius, edge);
    }
    @Override public void setAlpha(int a) {}
    @Override public void setColorFilter(ColorFilter cf) {}
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
