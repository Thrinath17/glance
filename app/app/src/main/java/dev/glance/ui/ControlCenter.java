package dev.glance.ui;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import org.json.JSONObject;

/**
 * Control Center in the style of Apple's (macOS Tahoe / iPadOS 26): frosted glass pills with a bright
 * rim, round icon buttons, a Now Playing tile and wide Display / Sound sliders. Pull down from the
 * top-right corner; the panel follows the finger. Tap outside or swipe up to close.
 *
 *   [ Wi-Fi           ] [ Now Playing  ]
 *   [ Auto brightness ] [              ]
 *   [ Photo slideshow ] ( rot ) ( off  )
 *   [ Clock at night        11 PM – 6 AM ]
 *   [ Display  ☼ ──────────────────── ☀ ]
 *   [ Sound    ◁ ──────────────────── ◁)) ]
 */
public class ControlCenter extends FrameLayout {
    public interface Host {
        float brightness(); void setBrightness(float v, boolean done); boolean autoBrightness(); void setAutoBrightness(boolean on);
        float volume(); void setVolume(float v, boolean done);
        boolean slideshow(); void setSlideshow(boolean on);
        boolean clockMode(); void setClockMode(boolean on); int clockStart(); int clockEnd(); void setClockStart(int m); void setClockEnd(int m);
        boolean rotationLocked(); void setRotationLocked(boolean on);
        void screenOff();
        String wifiName();
        void music(String cmd); void openMusic();
        void loadArt(String url, ImageView into);
        void controlCenterShown(boolean shown);
        /** The panel starts or stops moving (lets the activity cache the page underneath as one texture). */
        void controlCenterMoving(boolean moving);
    }
    static final int BLUE = 0xFF0A84FF, SUB = 0xD9FFFFFF;
    static final int P = 20, G = 12, ROW = 104, LEFT = 280, ROUND = 104, RIGHT = ROUND * 2 + G, FULL = LEFT + G + RIGHT, SLIDER = 96;

    private final Host host;
    private final View scrim;
    private final FrameLayout panel;
    private final Pill wifi, auto, slides, clock;
    private final Round rotation, off;
    private final TextView npTitle, npSub, fromT, toT;
    private final IconView npPlay;
    private final Cards.Rounded npArt;
    private final HSlider bright, vol;
    private String artUrl = "";
    private float panelH, openFrac;
    private ValueAnimator anim;
    private boolean open, dragging;
    private VelocityTracker vt;
    private float downY, startFrac;

    public ControlCenter(Context c, Host h) {
        super(c);
        host = h;
        scrim = new View(c) { @Override public boolean hasOverlappingRendering() { return false; } }; scrim.setBackgroundColor(0xB3000000); addView(scrim, new LayoutParams(-1, -1));
        panel = new FrameLayout(c);
        addView(panel, new LayoutParams(FULL + 2 * P, -2, Gravity.TOP | Gravity.RIGHT));
        int y = P;

        wifi = new Pill(c, "wifi", "Wi-Fi"); panel.addView(wifi, at(LEFT, ROW, P, y));
        Glass np = new Glass(c, 34); panel.addView(np, at(RIGHT, ROW * 2 + G, P + LEFT + G, y));
        npArt = new Cards.Rounded(c, 12); np.addView(npArt, at(72, 72, 18, 18));
        npTitle = UI.text(c, 18, Theme.semibold(), Theme.TEXT); np.addView(npTitle, at(RIGHT - 36, -2, 18, 104));
        npSub = UI.text(c, 14, Theme.medium(), SUB); np.addView(npSub, at(RIGHT - 36, -2, 18, 130));
        IconView prev = new IconView(c, "prev", 26); np.addView(prev, at(56, 56, 14, 150));
        npPlay = new IconView(c, "play", 30); np.addView(npPlay, at(60, 60, (RIGHT - 60) / 2, 148));
        IconView next = new IconView(c, "next", 26); np.addView(next, at(56, 56, RIGHT - 70, 150));
        Motion.pressable(prev, () -> host.music("previous"));
        Motion.pressable(next, () -> host.music("next"));
        Motion.pressable(npPlay, () -> { boolean p = "pause".equals(npPlay.icon()); npPlay.setIcon(p ? "play" : "pause"); host.music(p ? "pause" : "play"); });
        Motion.pressable(npArt, () -> { close(); host.openMusic(); });
        y += ROW + G;

        auto = new Pill(c, "sun", "Auto brightness"); panel.addView(auto, at(LEFT, ROW, P, y));
        Motion.pressable(auto, () -> { host.setAutoBrightness(!host.autoBrightness()); refresh(); });
        y += ROW + G;

        slides = new Pill(c, "photo", "Photo slideshow"); panel.addView(slides, at(LEFT, ROW, P, y));
        Motion.pressable(slides, () -> { host.setSlideshow(!host.slideshow()); refresh(); });
        rotation = new Round(c, "rotlock"); panel.addView(rotation, at(ROUND, ROUND, P + LEFT + G, y));
        Motion.pressable(rotation, () -> { host.setRotationLocked(!host.rotationLocked()); refresh(); });
        off = new Round(c, "moon"); panel.addView(off, at(ROUND, ROUND, P + LEFT + G + ROUND + G, y));
        Motion.pressable(off, () -> { close(); postDelayed(host::screenOff, Theme.T_BASE); });
        y += ROW + G;

        clock = new Pill(c, "clock", "Night clock"); panel.addView(clock, at(FULL, ROW, P, y));
        Motion.pressable(clock, () -> { host.setClockMode(!host.clockMode()); refresh(); });
        // Title on top, hours underneath: [−] 11:00 PM [+]  –  [−] 6:00 AM [+]   (30-minute steps)
        ((LayoutParams) clock.title.getLayoutParams()).topMargin = 14; clock.sub.setVisibility(GONE);
        LinearLayout hours = UI.row(c); hours.setGravity(Gravity.CENTER_VERTICAL);
        fromT = time(c); toT = time(c);
        hours.addView(step(c, "minus", () -> host.setClockStart(wrap(host.clockStart() - 30))), UI.lp(36, 36));
        hours.addView(fromT, UI.lp(86, -2));
        hours.addView(step(c, "plus", () -> host.setClockStart(wrap(host.clockStart() + 30))), UI.lp(36, 36));
        TextView to = UI.text(c, 16, Theme.medium(), SUB); to.setText("–"); to.setGravity(Gravity.CENTER); hours.addView(to, UI.lp(28, -2));
        hours.addView(step(c, "minus", () -> host.setClockEnd(wrap(host.clockEnd() - 30))), UI.lp(36, 36));
        hours.addView(toT, UI.lp(86, -2));
        hours.addView(step(c, "plus", () -> host.setClockEnd(wrap(host.clockEnd() + 30))), UI.lp(36, 36));
        clock.addView(hours, at(-2, 40, 92, 48));
        y += ROW + G;

        bright = new HSlider(c, "Display", "sunsmall", "sun", 0xFFFFD60A, (v, done) -> { host.setBrightness(v, done); if (done) refresh(); });
        panel.addView(bright, at(FULL, SLIDER, P, y));
        y += SLIDER + G;
        vol = new HSlider(c, "Sound", "voldown", "volup", BLUE, host::setVolume);
        panel.addView(vol, at(FULL, SLIDER, P, y));
        y += SLIDER + P;
        panelH = y;

        setVisibility(GONE);
        scrim.setOnClickListener(v -> close());
    }
    private static int wrap(int m) { return (m % 1440 + 1440) % 1440; }
    private TextView time(Context c) { TextView t = UI.text(c, 16, Theme.semibold(), Theme.TEXT); t.setGravity(Gravity.CENTER); return t; }
    private View step(Context c, String icon, Runnable r) {
        IconView v = new IconView(c, icon, 18).circle(0x33FFFFFF);
        Motion.pressable(v, () -> { r.run(); refresh(); });
        return v;
    }
    private static LayoutParams at(int w, int h, int x, int y) { LayoutParams lp = new LayoutParams(w, h); lp.leftMargin = x; lp.topMargin = y; return lp; }

    public boolean isOpen() { return getVisibility() == VISIBLE; }
    public void setLayerPaint(Paint p) { panel.setLayerType(LAYER_TYPE_HARDWARE, p); }

    static String hm(int m) { int h = m / 60 % 24, mm = m % 60; return (h % 12 == 0 ? 12 : h % 12) + ":" + String.format(java.util.Locale.US, "%02d", mm) + (h < 12 ? " AM" : " PM"); }
    public void refresh() {
        String ssid = host.wifiName();
        wifi.set(ssid != null, ssid != null ? ssid : "Not connected");
        boolean ab = host.autoBrightness(); auto.set(ab, ab ? "On · follows the day" : "Off · your level");
        boolean ss = host.slideshow(); slides.set(ss, ss ? "On · after 5 min idle" : "Off");
        boolean cm = host.clockMode(); clock.set(cm, cm ? "On" : "Off");
        fromT.setText(hm(host.clockStart())); toT.setText(hm(host.clockEnd()));
        rotation.set(host.rotationLocked());
        bright.set(host.brightness()); vol.set(host.volume());
    }
    /** Now Playing from the feed's music block. */
    public void setMusic(JSONObject m) {
        boolean connected = m != null && m.optBoolean("connected");
        boolean playing = connected && m.optString("track", "").length() > 0 && !m.isNull("track");
        npTitle.setText(playing ? m.optString("track") : "Not Playing");
        npSub.setText(playing ? m.optString("artist") : connected ? "Spotify" : "Spotify not connected");
        npPlay.setIcon(playing && m.optBoolean("isPlaying") ? "pause" : "play");
        String u = playing ? m.optString("art", "") : "";
        if (!u.equals(artUrl)) { artUrl = u; npArt.setImageBitmap(null); if (!u.isEmpty() && !"null".equals(u)) host.loadArt(u, npArt); }
    }

    // ------------------------------------------------------------------ motion
    private void setFrac(float f) {
        openFrac = Math.max(0, Math.min(1, f));
        panel.setTranslationY(-(panelH + 40) * (1 - openFrac));
        scrim.setAlpha(openFrac);
    }
    private void animateTo(final float to) {
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(openFrac, to);
        anim.setDuration((long) (Theme.T_BASE * Math.max(.45f, Math.abs(to - openFrac))));
        anim.setInterpolator(Theme.EASE);
        anim.addUpdateListener(a -> setFrac((float) a.getAnimatedValue()));
        host.controlCenterMoving(true);
        anim.addListener(new android.animation.AnimatorListenerAdapter() {
            boolean cancelled;
            @Override public void onAnimationCancel(android.animation.Animator x) { cancelled = true; }
            @Override public void onAnimationEnd(android.animation.Animator x) {
                if (cancelled) return;
                if (to <= 0) setVisibility(GONE);
                host.controlCenterMoving(false);
            }
        });
        anim.start();
        boolean nowOpen = to > 0;
        if (nowOpen != open) { open = nowOpen; host.controlCenterShown(open); }
    }
    private void show() {
        if (getVisibility() == VISIBLE) return;
        refresh(); setVisibility(VISIBLE); setFrac(0);
        // Draw the panel into its GPU layer once, right after layout and before the first frame: while it starts
        // off-screen the layer isn't built, and the slide-in would re-render every tile each frame (~30 fps).
        getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() { getViewTreeObserver().removeOnPreDrawListener(this); panel.buildLayer(); return true; }
        });
    }
    public void openNow() { show(); animateTo(1); }
    public void close() { if (isOpen()) animateTo(0); }

    /** Drag that started in the top-right hot zone (routed here by the activity). */
    public void dragFromEdge(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: if (anim != null) anim.cancel(); dragging = true; show(); host.controlCenterMoving(true); downY = e.getRawY(); startFrac = openFrac; vt = VelocityTracker.obtain(); vt.addMovement(e); break;
            case MotionEvent.ACTION_MOVE: if (vt != null) vt.addMovement(e); setFrac(startFrac + (e.getRawY() - downY) / panelH); break;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                dragging = false; float v = 0;
                if (vt != null) { vt.addMovement(e); vt.computeCurrentVelocity(1000); v = vt.getYVelocity(); vt.recycle(); vt = null; }
                animateTo(v > 500 || (v > -500 && openFrac > .35f) ? 1 : 0);
                break;
        }
    }
    // swipe up anywhere while open closes it (except on a slider, which drags sideways)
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

    // ------------------------------------------------------------------ glass parts
    /** Frosted glass: translucent grey fill, a soft top sheen and a bright rim (Liquid Glass look, no runtime blur). */
    static class Glass extends FrameLayout {
        final float radius; final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), rim = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF r = new RectF();
        boolean pill;
        Glass(Context c, float radius) { super(c); this.radius = radius; setWillNotDraw(false); rim.setStyle(Paint.Style.STROKE); rim.setStrokeWidth(1.5f); }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            fill.setShader(new LinearGradient(0, 0, 0, h, 0xF0333336, 0xF0242426, Shader.TileMode.CLAMP));
            rim.setShader(new LinearGradient(0, 0, 0, h, 0x80FFFFFF, 0x26FFFFFF, Shader.TileMode.CLAMP));
        }
        @Override protected void onDraw(Canvas c) {
            float rad = pill ? getHeight() / 2f : radius;
            r.set(.75f, .75f, getWidth() - .75f, getHeight() - .75f);
            c.drawRoundRect(r, rad, rad, fill); c.drawRoundRect(r, rad, rad, rim);
        }
    }
    /** Pill with a round icon on the left (white with a blue glyph when on), title and status. */
    static class Pill extends Glass {
        final View circle; final IconView icon; final TextView title, sub;
        Pill(Context c, String iconName, String name) {
            super(c, 0); pill = true;
            circle = new View(c);
            icon = new IconView(c, iconName, 26);
            addView(circle, at(64, 64, 20, 20)); addView(icon, at(64, 64, 20, 20));
            title = UI.text(c, 18, Theme.semibold(), Theme.TEXT); title.setText(name); addView(title, at(-2, -2, 98, 28));
            sub = UI.text(c, 14, Theme.medium(), SUB); addView(sub, at(-2, -2, 98, 54));
        }
        void set(boolean on, String status) {
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL); g.setColor(on ? 0xFFFFFFFF : 0x33FFFFFF);
            circle.setBackground(g); icon.color(on ? BLUE : Theme.TEXT); sub.setText(status);
        }
    }
    /** Round icon button. */
    static class Round extends Glass {
        final IconView icon; boolean on;
        Round(Context c, String iconName) { super(c, 0); pill = true; icon = new IconView(c, iconName, 34); addView(icon, new LayoutParams(-1, -1)); }
        void set(boolean o) { on = o; icon.color(o ? BLUE : Theme.TEXT); setBackgroundDrawable(null); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            if (!on) { super.onDraw(c); return; }
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(0xFFFFFFFF);
            c.drawCircle(getWidth() / 2f, getHeight() / 2f, Math.min(getWidth(), getHeight()) / 2f - .75f, p);
        }
    }
    /** Wide Apple slider: title, then a fully rounded track with a small icon at each end. Tap or drag anywhere on
     *  the track; the end icons glow in the slider's colour while it moves (yellow for Display, blue for Sound). */
    static class HSlider extends Glass {
        interface Cb { void change(float v, boolean done); }
        final Cb cb; final int tint; final String lo, hi; final TextView label;
        float v = .5f, glow; boolean active;
        final Paint track = new Paint(Paint.ANTI_ALIAS_FLAG), halo = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF tr = new RectF();
        ValueAnimator glowAnim;
        HSlider(Context c, String name, String lo, String hi, int tint, Cb cb) {
            super(c, 0); pill = true; this.cb = cb; this.tint = tint; this.lo = lo; this.hi = hi;
            label = UI.text(c, 18, Theme.semibold(), Theme.TEXT); label.setText(name); addView(label, at(-2, -2, 30, 14));
        }
        void set(float x) { if (!active) { v = x; invalidate(); } }
        private float trackL() { return 64; }
        private float trackR() { return getWidth() - 64; }
        private void glowTo(float to) {
            if (glowAnim != null) glowAnim.cancel();
            glowAnim = ValueAnimator.ofFloat(glow, to); glowAnim.setDuration(to > glow ? Theme.T_FAST : Theme.T_BASE * 2);
            glowAnim.addUpdateListener(a -> { glow = (float) a.getAnimatedValue(); invalidate(); }); glowAnim.start();
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = Math.max(0, Math.min(1, (e.getX() - trackL()) / (trackR() - trackL())));
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN: active = true; getParent().requestDisallowInterceptTouchEvent(true); v = x; cb.change(v, false); glowTo(1f); invalidate(); return true;
                case MotionEvent.ACTION_MOVE: v = x; cb.change(v, false); invalidate(); return true;
                case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL: active = false; cb.change(v, true); glowTo(0f); return true;
            }
            return true;
        }
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            float h = getHeight(), cy = h * .66f, th = active ? 12 : 9, l = trackL(), r = trackR();
            tr.set(l, cy - th / 2, r, cy + th / 2);
            track.setColor(0x40FFFFFF); c.drawRoundRect(tr, th / 2, th / 2, track);
            tr.set(l, cy - th / 2, l + Math.max(th, (r - l) * v), cy + th / 2);
            track.setColor(0xFFFFFFFF); c.drawRoundRect(tr, th / 2, th / 2, track);
            drawEnd(c, lo, 30, cy, 20);
            drawEnd(c, hi, getWidth() - 30, cy, 26);
        }
        private void drawEnd(Canvas c, String icon, float cx, float cy, float s) {
            if (glow > 0.01f) { halo.setShader(new RadialGradient(cx, cy, s * 1.4f, Theme.alpha(tint, .5f * glow), Theme.alpha(tint, 0f), Shader.TileMode.CLAMP)); c.drawCircle(cx, cy, s * 1.4f, halo); }
            Icons.draw(c, icon, cx - s / 2, cy - s / 2, s, Theme.mix(Theme.TEXT, tint, glow));
        }
    }
}
