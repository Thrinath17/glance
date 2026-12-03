package dev.glance.ui;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** One icon, optionally inside a filled/glass circle. */
public class IconView extends View {
    private String name;
    public int tag;
    private int color = Theme.TEXT, circle = 0;
    private float iconSize;
    private boolean ring;
    private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);

    public IconView(Context c, String name, float iconSize) { super(c); this.name = name; this.iconSize = iconSize; }
    public IconView color(int c) { color = c; invalidate(); return this; }
    /** Draw a filled circle behind the icon (0 = none). */
    public IconView circle(int c) { circle = c; invalidate(); return this; }
    public IconView ring(boolean r) { ring = r; invalidate(); return this; }
    private float squareR = -1;
    /** Filled rounded square behind the icon (an app-icon tile). */
    public IconView square(int c, float radius) { circle = c; squareR = radius; invalidate(); return this; }
    public void setIcon(String n) { if (!n.equals(name)) { name = n; invalidate(); } }
    public String icon() { return name; }

    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        if (circle != 0) { bg.setStyle(Paint.Style.FILL); bg.setColor(circle);
            if (squareR >= 0) c.drawRoundRect(new RectF(0, 0, w, h), squareR, squareR, bg); else c.drawCircle(w / 2, h / 2, Math.min(w, h) / 2, bg); }
        if (ring) { bg.setStyle(Paint.Style.STROKE); bg.setStrokeWidth(1); bg.setColor(Theme.GLASS_TOP); c.drawCircle(w / 2, h / 2, Math.min(w, h) / 2 - .5f, bg); }
        Icons.draw(c, name, (w - iconSize) / 2, (h - iconSize) / 2, iconSize, color);
    }
}
