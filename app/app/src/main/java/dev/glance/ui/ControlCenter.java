package dev.glance.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;

/**
 * iPad-style Control Center: pull down from the top-right corner. Tiles float over a dimmed screen:
 * Night mode (tap), Brightness and Volume (iOS-style fill sliders), and the night-mode schedule.
 * The panel follows the finger; release snaps open or closed. Tap outside or swipe up to close.
 */
public class ControlCenter extends FrameLayout {
    public interface Host {
        boolean nightOn(); void setNight(boolean on);
        boolean nightAuto(); void setNightAuto(boolean on);
        int nightStart(); void setNightStart(int minutes); int nightEnd();
        float brightness(); void setBrightness(float v, boolean done); boolean autoBrightness(); void setAutoBrightness(boolean on);
        float volume(); void setVolume(float v, boolean done);
        boolean slideshow(); void setSlideshow(boolean on);
        boolean clockMode(); void setClockMode(boolean on); int clockStart(); int clockEnd();
        void controlCenterShown(boolean shown);
    }
    static final int TILE = 0xD92C2C2E, TILE_ON = 0xF2F2F2F7, DIM = 0xFF8E8E93;
    private final Host host;
    private final View scrim;
    private final FrameLayout panel;
    private final Tile auto, clock, slides;
    private final TextView autoSub, clockSub, slidesSub;
    private final VSlider bright, vol;
    private float panelH = 560, openFrac;   // 0 closed … 1 open
    private ValueAnimator anim;
    private boolean open;
    private VelocityTracker vt;
    private float downY, startFrac;

    public ControlCenter(Context c, Host h) {
        super(c);
        host = h;
        scrim = new View(c); scrim.setBackgroundColor(0x99000000); addView(scrim, new LayoutParams(-1, -1));
        panel = new FrameLayout(c);
        addView(panel, new LayoutParams(440, -2, Gravity.TOP | Gravity.RIGHT));
        // iPad proportions: square-ish tiles on the left, two narrow tall sliders on the right.
        int p = 20, colW = 284, sw = 84, gap = 16, full = colW + gap + sw + gap + sw;

        clock = new Tile(c); clock.setPadding(18, 18, 18, 18);
        IconView ci = new IconView(c, "clock", 24); clock.addView(ci, at(44, 44, 0, 4));
        TextView ct = UI.text(c, 18, Theme.semibold(), Theme.TEXT); ct.setText("Clock at night"); clock.addView(ct, at(-2, -2, 56, 4));
        clockSub = UI.text(c, 14, Theme.medium(), DIM); clock.addView(clockSub, at(-2, -2, 56, 30));
        clock.icon = ci; clock.labels = new TextView[]{ct, clockSub};
        panel.addView(clock, at(colW, 96, p, p));
        Motion.pressable(clock, () -> { host.setClockMode(!host.clockMode()); refresh(); });

        auto = new Tile(c); auto.setPadding(18, 18, 18, 18);
        IconView ai = new IconView(c, "sun", 24); auto.addView(ai, at(44, 44, 0, 4));
        TextView at1 = UI.text(c, 18, Theme.semibold(), Theme.TEXT); at1.setText("Auto brightness"); auto.addView(at1, at(-2, -2, 56, 4));
        autoSub = UI.text(c, 14, Theme.medium(), DIM); auto.addView(autoSub, at(-2, -2, 56, 30));
        auto.icon = ai; auto.labels = new TextView[]{at1, autoSub};
        panel.addView(auto, at(colW, 96, p, p + 96 + gap));
        Motion.pressable(auto, () -> { host.setAutoBrightness(!host.autoBrightness()); refresh(); });

        int sh = 96 + gap + 96;
        bright = new VSlider(c, "sun", (v, done) -> { host.setBrightness(v, done); if (done) refresh(); });
        panel.addView(bright, at(sw, sh, p + colW + gap, p));
        vol = new VSlider(c, "volup", host::setVolume);
        panel.addView(vol, at(sw, sh, p + colW + gap + sw + gap, p));
        int y = p + sh + gap;
        slides = new Tile(c); slides.setPadding(18, 18, 18, 18);
        IconView pi = new IconView(c, "photo", 24); slides.addView(pi, at(44, 44, 0, 4));
        TextView pt = UI.text(c, 18, Theme.semibold(), Theme.TEXT); pt.setText("Photo slideshow"); slides.addView(pt, at(-2, -2, 56, 4));
        slidesSub = UI.text(c, 14, Theme.medium(), DIM); slides.addView(slidesSub, at(-2, -2, 56, 30));
        slides.icon = pi; slides.labels = new TextView[]{pt, slidesSub};
        panel.addView(slides, at(full, 96, p, y));
        Motion.pressable(slides, () -> { host.setSlideshow(!host.slideshow()); refresh(); });
        y += 96 + p;
        ((LayoutParams) panel.getLayoutParams()).width = full + 2 * p;
        panelH = y;

        setVisibility(GONE);
        scrim.setOnClickListener(v -> close());
    }
    private static LayoutParams at(int w, int h, int x, int y) { LayoutParams lp = new LayoutParams(w, h); lp.leftMargin = x; lp.topMargin = y; return lp; }

    public boolean isOpen() { return getVisibility() == VISIBLE; }
    /** Night mode filter for the whole Control Center layer. */
    public void setLayerPaint(Paint p) { panel.setLayerType(LAYER_TYPE_HARDWARE, p); }

    static String hm(int m) { int h = m / 60 % 24, mm = m % 60; return (h % 12 == 0 ? 12 : h % 12) + ":" + String.format(java.util.Locale.US, "%02d", mm) + (h < 12 ? " AM" : " PM"); }
    public void refresh() {
        bright.invalidate(); vol.invalidate();
        boolean ss = host.slideshow(); slides.setOn(ss);
        slidesSub.setText((ss ? "On · " : "Off · ") + "favourites after 5 min idle, " + hm(host.clockEnd()).replace(":00", "") + " – " + hm(host.clockStart()).replace(":00", ""));
        boolean cm = host.clockMode(); clock.setOn(cm);
        clockSub.setText((cm ? "On · " : "Off · ") + hm(host.clockStart()).replace(":00", "") + " – " + hm(host.clockEnd()).replace(":00", ""));
        boolean ab = host.autoBrightness(); auto.setOn(ab); autoSub.setText(ab ? "On · follows the time of day" : "Off · your level");
        bright.set(host.brightness()); vol.set(host.volume());
    }

    // ------------------------------------------------------------------ motion
    private void setFrac(float f) {
        openFrac = Math.max(0, Math.min(1, f));
        panel.setTranslationY(-(panelH + 40) * (1 - openFrac));
        scrim.setAlpha(openFrac);
    }
    private boolean dragging;
    private void animateTo(final float to) {
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(openFrac, to);
        anim.setDuration((long) (Theme.T_BASE * Math.max(.45f, Math.abs(to - openFrac))));
        anim.setInterpolator(Theme.EASE);
        anim.addUpdateListener(a -> setFrac((float) a.getAnimatedValue()));
        if (to <= 0) anim.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator x) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator x) { if (!cancelled) setVisibility(GONE); }
        });
        anim.start();
        boolean nowOpen = to > 0;
        if (nowOpen != open) { open = nowOpen; host.controlCenterShown(open); }
    }
    private void show() { if (getVisibility() != VISIBLE) { refresh(); setVisibility(VISIBLE); setFrac(0); } }
    public void openNow() { show(); animateTo(1); }
    public void close() { if (isOpen()) animateTo(0); }

    /** Drag that started in the top-right hot zone (routed here by the activity). */
    public void dragFromEdge(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: if (anim != null) anim.cancel(); dragging = true; show(); downY = e.getRawY(); startFrac = openFrac; vt = VelocityTracker.obtain(); vt.addMovement(e); break;
            case MotionEvent.ACTION_MOVE: vt.addMovement(e); setFrac(startFrac + (e.getRawY() - downY) / panelH); break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                dragging = false; float v = 0;
                if (vt != null) { vt.addMovement(e); vt.computeCurrentVelocity(1000); v = vt.getYVelocity(); vt.recycle(); vt = null; }
                animateTo(v > 500 || (v > -500 && openFrac > .35f) ? 1 : 0);
                break;
        }
    }
    // swipe up anywhere while open closes it
    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { downY = e.getRawY(); startFrac = openFrac; }
        if (e.getActionMasked() == MotionEvent.ACTION_MOVE && downY - e.getRawY() > 24 && !insideSlider(e)) { dragging = true; vt = VelocityTracker.obtain(); return true; }
        return false;
    }
    private boolean insideSlider(MotionEvent e) {
        for (View s : new View[]{bright, vol}) { int[] l = new int[2]; s.getLocationOnScreen(l);
            if (e.getRawX() >= l[0] && e.getRawX() <= l[0] + s.getWidth() && e.getRawY() >= l[1] && e.getRawY() <= l[1] + s.getHeight()) return true; }
        return false;
    }
    @Override public boolean onTouchEvent(MotionEvent e) {
        if (!dragging) return super.onTouchEvent(e);
        if (vt != null) vt.addMovement(e);
        if (e.getActionMasked() == MotionEvent.ACTION_MOVE) setFrac(startFrac + (e.getRawY() - downY) / panelH);
        if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) dragFromEdge(e);
        return true;
    }

    // ------------------------------------------------------------------ parts
    static class Tile extends FrameLayout {
        IconView icon; TextView[] labels = new TextView[0]; Switch toggle; boolean on;
        final GradientDrawable bg = new GradientDrawable();
        Tile(Context c) { super(c); bg.setCornerRadius(26); bg.setColor(TILE); setBackground(bg); }
        void setOn(boolean o) {
            on = o;
            boolean dark = o && !Theme.red;   // at night an "on" tile stays dim (no bright slab in a dark bedroom)
            bg.setColor(!o ? TILE : Theme.red ? 0xFF3A3A3C : TILE_ON);
            if (icon != null) icon.color(dark ? 0xFF1C1C1E : Theme.TEXT);
            for (int i = 0; i < labels.length; i++) labels[i].setTextColor(dark ? (i == 0 ? 0xFF1C1C1E : 0xFF48484A) : (i == 0 ? Theme.TEXT : DIM));
        }
    }
    /** iOS switch. */
    static class Switch extends View {
        boolean checked; float k; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF r = new RectF();
        Switch(Context c) { super(c); }
        void setChecked(boolean c) {
            if (c == checked && getTag() != null) return; checked = c; setTag(1);
            ValueAnimator a = ValueAnimator.ofFloat(k, c ? 1 : 0); a.setDuration(Theme.T_FAST); a.addUpdateListener(v -> { k = (float) v.getAnimatedValue(); invalidate(); }); a.start();
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            r.set(0, 0, w, h); p.setColor(Theme.mix(0x52787880, 0xFF30D158, k)); c.drawRoundRect(r, h / 2, h / 2, p);
            p.setColor(0xFFFFFFFF); c.drawCircle(h / 2 + (w - h) * k, h / 2, h / 2 - 3, p);
        }
    }
    /** iOS Control Center slider: a tall rounded bar that fills from the bottom; drag anywhere (relative). */
    static class VSlider extends View {
        interface Cb { void change(float v, boolean done); }
        final String icon; final Cb cb; final int tint; float v = .5f, startV, startY, glow; boolean active;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG), edge = new Paint(Paint.ANTI_ALIAS_FLAG), halo = new Paint(Paint.ANTI_ALIAS_FLAG);
        final RectF r = new RectF(); final Path clip = new Path();
        android.animation.ValueAnimator glowAnim;
        /** tint: the icon's colour while it's being moved — yellow for brightness, blue for volume, like iOS. */
        VSlider(Context c, String icon, Cb cb) {
            super(c); this.icon = icon; this.cb = cb;
            tint = "sun".equals(icon) ? 0xFFFFD60A : 0xFF0A84FF;
            edge.setStyle(Paint.Style.STROKE); edge.setStrokeWidth(2.5f); edge.setColor(0x47FFFFFF);
        }
        void set(float x) { if (!active) { v = x; invalidate(); } }
        private void glowTo(float to) {
            if (glowAnim != null) glowAnim.cancel();
            glowAnim = android.animation.ValueAnimator.ofFloat(glow, to); glowAnim.setDuration(to > glow ? Theme.T_FAST : Theme.T_BASE * 2);
            glowAnim.addUpdateListener(a -> { glow = (float) a.getAnimatedValue(); invalidate(); }); glowAnim.start();
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: active = true; startV = v; startY = e.getY(); getParent().requestDisallowInterceptTouchEvent(true);
                    animate().scaleX(1.06f).scaleY(1.03f).setDuration(Theme.T_FAST).start(); glowTo(1f); return true;
                case MotionEvent.ACTION_MOVE: v = Math.max(0, Math.min(1, startV + (startY - e.getY()) / getHeight())); cb.change(v, false); invalidate(); return true;
                case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: active = false; cb.change(v, true);
                    animate().scaleX(1f).scaleY(1f).setDuration(Theme.T_FAST).start(); glowTo(0f); return true;
            }
            return true;
        }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), rad = 24;
            r.set(1.25f, 1.25f, w - 1.25f, h - 1.25f);
            p.setShader(null); p.setColor(TILE); c.drawRoundRect(r, rad, rad, p);
            c.save(); clip.reset(); clip.addRoundRect(r, rad, rad, Path.Direction.CW); c.clipRect(0, h * (1 - v), w, h);
            p.setColor(Theme.red ? 0xFF343436 : 0xFFF2F2F7); c.drawRoundRect(r, rad, rad, p); c.restore();
            c.drawRoundRect(r, rad, rad, edge);                            // the crisp iOS outline
            float s = 28, cx = w / 2, cy = h - s / 2 - 22;
            boolean onFill = v * h > 64;
            int base = onFill && !Theme.red ? 0xFF3A3A3C : Theme.TEXT;
            if (glow > 0.01f && !Theme.red) {                              // soft coloured glow behind the icon while moving
                halo.setShader(new RadialGradient(cx, cy, s * 1.5f, Theme.alpha(tint, .55f * glow), Theme.alpha(tint, 0f), Shader.TileMode.CLAMP));
                c.drawCircle(cx, cy, s * 1.5f, halo);
            }
            int col = Theme.red ? Theme.TEXT : Theme.mix(base, tint, glow);
            Icons.draw(c, icon, cx - s / 2, cy - s / 2, s, col);
        }
    }
}
