package dev.glance.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Big thin clock. Changed digits roll: the old one rises and fades, the new one rises in from below. */
public class ClockView extends View {
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private String cur = "", old = "";
    private float progress = 1f;
    private ValueAnimator anim;
    private int color = Theme.TEXT;
    private float size;
    private boolean centered;
    /** Fill the parent's width and centre the digits (no re-layout when the width of the time changes). */
    public void setCentered(boolean c) { centered = c; requestLayout(); }

    public ClockView(Context c, float size) {
        super(c);
        this.size = size;
        p.setTypeface(Theme.thin()); p.setTextSize(size); p.setColor(color);
    }
    public void setColor(int c) { color = c; invalidate(); }
    public void setSize(float s) { size = s; p.setTextSize(s); requestLayout(); invalidate(); }

    public void setTime(String t, boolean animate) {
        if (t.equals(cur)) return;
        old = cur; cur = t;
        if (old.length() != cur.length()) requestLayout();   // e.g. 9:59 → 10:00
        if (!animate || old.isEmpty() || old.length() != cur.length()) { progress = 1f; requestLayout(); invalidate(); return; }
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(0, 1);
        anim.setDuration(Theme.T_BASE + 160); anim.setInterpolator(Theme.EASE);
        anim.addUpdateListener(a -> { progress = (float) a.getAnimatedValue(); invalidate(); });
        setLayerType(LAYER_TYPE_HARDWARE, null);
        anim.addListener(new android.animation.AnimatorListenerAdapter() { @Override public void onAnimationEnd(android.animation.Animator a) { setLayerType(LAYER_TYPE_NONE, null); } });
        anim.start();
    }

    /** Width of this time pattern with every digit at its widest, so a rolling digit can never be clipped
     *  (Inter's digits are proportional: "1" is much narrower than "2"). */
    private float stableWidth() {
        String t = cur.isEmpty() ? "00:00" : cur;
        float widest = 0; for (char d = '0'; d <= '9'; d++) widest = Math.max(widest, p.measureText(String.valueOf(d)));
        float w = 0; for (int i = 0; i < t.length(); i++) { char ch = t.charAt(i); w += Character.isDigit(ch) ? widest : p.measureText(String.valueOf(ch)); }
        return w;
    }
    @Override protected void onMeasure(int w, int h) {
        int hh = (int) Math.ceil(size * 0.80f);   // digits need cap height only: ~0.72 em above the baseline, a hair below
        if (centered || MeasureSpec.getMode(w) == MeasureSpec.EXACTLY) { setMeasuredDimension(MeasureSpec.getSize(w), hh); return; }
        int want = (int) Math.ceil(stableWidth()) + 8;
        if (MeasureSpec.getMode(w) == MeasureSpec.AT_MOST) want = Math.min(want, MeasureSpec.getSize(w));
        setMeasuredDimension(want, hh);
    }

    @Override protected void onDraw(Canvas c) {
        float base = size * 0.765f, x = centered ? (getWidth() - p.measureText(cur)) / 2f : 0;
        int ch = (int) (size * 0.30f);
        c.save(); c.clipRect(0, -ch, getWidth(), getHeight() + ch);
        for (int i = 0; i < cur.length(); i++) {
            String n = cur.substring(i, i + 1);
            float w = p.measureText(n);
            boolean changed = progress < 1f && i < old.length() && old.charAt(i) != cur.charAt(i);
            if (changed) {
                String o = old.substring(i, i + 1);
                float e = progress;
                p.setColor(Theme.alpha(color, 1f - Math.min(1f, e * 1.6f)));
                c.drawText(o, x, base - e * size * 0.32f, p);
                p.setColor(Theme.alpha(color, Math.max(0f, e * 1.4f - .4f)));
                c.drawText(n, x, base + (1f - e) * size * 0.32f, p);
            } else {
                p.setColor(color);
                c.drawText(n, x, base, p);
            }
            x += w;
        }
        c.restore();
    }
}
