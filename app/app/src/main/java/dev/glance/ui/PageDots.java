package dev.glance.ui;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Small page icons at the bottom (like iPhone page dots): the current page bright, the rest dim. Follows the swipe. */
public class PageDots extends View {
    private final String[] icons;
    private float pos;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final float SIZE = 17, GAP = 34;
    public PageDots(Context c, String[] icons) { super(c); this.icons = icons; setLayerType(LAYER_TYPE_HARDWARE, null); }
    public void setPosition(float position) { if (position != pos) { pos = position; invalidate(); } }
    public void setLayerPaint(Paint lp) { setLayerType(LAYER_TYPE_HARDWARE, lp); }
    @Override protected void onMeasure(int w, int h) { setMeasuredDimension((int) (icons.length * GAP + 28), 44); }
    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        p.setColor(0x73000000); RectF r = new RectF(0, 0, w, h); c.drawRoundRect(r, h / 2, h / 2, p);   // legibility pill
        float x0 = (w - icons.length * GAP) / 2;
        for (int i = 0; i < icons.length; i++) {
            float k = Math.max(0, 1 - Math.abs(pos - i));            // 1 on the current page, fading between
            int col = Theme.alpha(Theme.TEXT, .34f + .66f * k);
            float s = SIZE + 3 * k;
            Icons.draw(c, icons[i], x0 + i * GAP + (GAP - s) / 2, (h - s) / 2, s, col);
        }
    }
}
