package dev.glance.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;
import java.util.ArrayList;
import java.util.List;

/**
 * Horizontal pages, like the iPhone home screen: the page follows the finger, flings snap to the
 * next page, the ends rubber-band. Vertical drags are never claimed (they can't get stuck), taps
 * pass straight through to the page, and a new touch catches a page mid-flight.
 * Each page keeps its own GPU layer, so a swipe only moves textures (60 fps on the frame).
 */
public class Pager extends FrameLayout {
    public interface Listener { void onPage(int index); void onScroll(float position); }
    private final List<View> pages = new ArrayList<>();
    private final int slop;
    private float offset;              // scroll position in px (page i sits at i * W)
    private int index;
    private Listener listener;
    private ValueAnimator anim;
    private VelocityTracker vt;
    private float downX, downY, startOffset;
    private boolean dragging, vertical;
    private int pointer = -1;
    private android.graphics.Paint layerPaint;

    public Pager(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
        setMotionEventSplittingEnabled(false);
    }
    public void setListener(Listener l) { listener = l; }
    public int page() { return index; }
    public int count() { return pages.size(); }
    private int w() { return getWidth() > 0 ? getWidth() : 1280; }

    private final java.util.Set<View> transparent = new java.util.HashSet<>(), unfiltered = new java.util.HashSet<>();
    /** A page that keeps its real colours in night mode (album artwork). */
    public void keepColours(View v) { unfiltered.add(v); applyLayer(v); }
    /** Opaque pages keep a GPU layer (a swipe just slides a texture). A transparent page (Home, over the
     *  Earth) draws directly instead: a full-screen transparent layer costs a blend every frame (~45 fps). */
    public void addPage(View v, boolean opaque) {
        pages.add(v);
        addView(v, new LayoutParams(-1, -1));
        if (!opaque) transparent.add(v);
        applyLayer(v);
        place();
    }
    public void addPage(View v) { addPage(v, true); }
    private void applyLayer(View v) {
        if (transparent.contains(v) && layerPaint == null) { v.setLayerType(LAYER_TYPE_NONE, null); v.setBackgroundDrawable(null); }
        else { if (transparent.contains(v)) v.setBackgroundColor(0xFF000000); v.setLayerType(LAYER_TYPE_HARDWARE, unfiltered.contains(v) ? null : layerPaint); }
    }
    /** Night mode: every page's layer gets the red filter (null = normal). At night the transparent page
     *  gets a black background (the Earth is hidden anyway), so its layer is opaque and cheap. */
    public void setLayerPaint(android.graphics.Paint p) { layerPaint = p; for (View v : pages) applyLayer(v); }

    /** While something slides over a still page (Control Center), the transparent Home page is drawn from a
     *  GPU layer, so each frame is one texture instead of its whole view tree. Off again when the motion ends. */
    public void holdLayer(boolean hold) {
        View v = index < pages.size() ? pages.get(index) : null;
        if (v == null || !transparent.contains(v) || layerPaint != null) return;
        if (hold) { if (v.getLayerType() != LAYER_TYPE_HARDWARE) { v.setLayerType(LAYER_TYPE_HARDWARE, null); v.buildLayer(); } }
        else v.setLayerType(LAYER_TYPE_NONE, null);
    }

    @Override protected void onLayout(boolean changed, int l, int t, int r, int b) { super.onLayout(changed, l, t, r, b); if (changed) { offset = index * w(); place(); } }

    private void place() {
        int W = w();
        for (int i = 0; i < pages.size(); i++) {
            View v = pages.get(i);
            float x = i * W - offset;
            v.setTranslationX(x);
            int vis = Math.abs(x) < W * 2 - 1 ? VISIBLE : INVISIBLE;   // neighbours stay ready (off-screen = not drawn)
            if (v.getVisibility() != vis) v.setVisibility(vis);
        }
        if (listener != null) listener.onScroll(offset / W);
    }

    public void go(int i, boolean animate) {
        i = Math.max(0, Math.min(pages.size() - 1, i));
        if (!animate) { stop(); offset = i * w(); place(); setIndex(i); return; }
        settle(i, 0);
    }
    private void setIndex(int i) { if (i != index) { index = i; if (listener != null) listener.onPage(i); } }
    private void stop() { if (anim != null) { anim.removeAllListeners(); anim.cancel(); anim = null; } }

    private void settle(final int target, float velocity) {
        stop();
        final float from = offset, to = target * w();
        float dist = Math.abs(to - from);
        if (dist < 1) { offset = to; place(); setIndex(target); return; }
        // Faster flings land faster; never slower than the base duration.
        long dur = (long) Math.max(220, Math.min(Theme.T_BASE, dist / Math.max(1f, Math.abs(velocity)) * 1000 * 1.6f));
        if (velocity == 0) dur = Theme.T_BASE;
        anim = ValueAnimator.ofFloat(from, to);
        anim.setDuration(dur);
        anim.setInterpolator(Theme.EASE);
        anim.addUpdateListener(a -> { offset = (float) a.getAnimatedValue(); place(); });
        anim.addListener(new AnimatorListenerAdapter() { @Override public void onAnimationEnd(Animator a) { offset = to; place(); anim = null; setIndex(target); logSettled(); prewarm(); } });
        anim.start();
    }

    /** After a page settles, build the neighbours' GPU layers while idle so the next swipe starts instantly. */
    private void prewarm() {
        postDelayed(() -> {
            if (anim != null || dragging) return;
            for (int d = -1; d <= 1; d += 2) {
                int i = index + d; if (i < 0 || i >= pages.size()) continue;
                View v = pages.get(i);
                if (v.getLayerType() == LAYER_TYPE_HARDWARE && v.getVisibility() == VISIBLE) v.buildLayer();
            }
        }, 120);
    }
    private void logSettled() {
        int vis = 0; for (View v : pages) if (v.getVisibility() == VISIBLE && Math.abs(v.getTranslationX()) < w() - 1) vis++;
        android.util.Log.i("Glance", "settled page=" + index + " visible=" + vis + " offset=" + Math.round(offset - index * w()));
    }

    // ------------------------------------------------------------------ touch
    @Override public boolean onInterceptTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                begin(e);
                if (anim != null) { stop(); dragging = true; return true; }   // catch a page mid-flight
                return false;
            case MotionEvent.ACTION_MOVE:
                if (vertical || pointer < 0) return false;
                int pi = e.findPointerIndex(pointer); if (pi < 0) return false;
                float dx = e.getX(pi) - downX, dy = e.getY(pi) - downY;
                track(e);
                if (!dragging && Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx)) { vertical = true; return false; }
                if (!dragging && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.2f) { dragging = true; downX = e.getX(pi); startOffset = offset; getParent().requestDisallowInterceptTouchEvent(true); }
                return dragging;
            case MotionEvent.ACTION_UP: case MotionEvent.ACTION_CANCEL:
                end();
                return false;
        }
        return dragging;
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: begin(e); return true;
            case MotionEvent.ACTION_POINTER_UP:
                if (e.getPointerId(e.getActionIndex()) == pointer) {   // primary finger lifted: hand over
                    int ni = e.getActionIndex() == 0 ? 1 : 0;
                    pointer = e.getPointerId(ni); downX = e.getX(ni); startOffset = offset;
                }
                return true;
            case MotionEvent.ACTION_MOVE: {
                int pi = e.findPointerIndex(pointer); if (pi < 0) return true;
                track(e);
                float dx = e.getX(pi) - downX, dy = e.getY(pi) - downY;
                if (!dragging) {
                    if (vertical) return true;                                    // a vertical gesture never pages
                    if (Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx)) { vertical = true; return true; }
                    if (Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.2f) { dragging = true; downX = e.getX(pi); startOffset = offset; dx = 0; }
                    else return true;
                }
                float o = startOffset - dx, max = (pages.size() - 1) * w();
                if (o < 0) o = o * .35f; else if (o > max) o = max + (o - max) * .35f;   // rubber band
                offset = o; place();
                return true;
            }
            case MotionEvent.ACTION_UP: {
                float v = 0;
                if (vt != null) { track(e); vt.computeCurrentVelocity(1000); v = vt.getXVelocity(pointer); }
                if (!dragging) { settle(index, 0); end(); return true; }
                int target = Math.round(offset / w());
                if (Math.abs(v) > 420) target = v < 0 ? (int) Math.floor(offset / w()) + 1 : (int) Math.ceil(offset / w()) - 1;
                target = Math.max(0, Math.min(pages.size() - 1, target));
                settle(target, v);
                end();
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                settle(Math.max(0, Math.min(pages.size() - 1, Math.round(offset / w()))), 0);
                end();
                return true;
        }
        return true;
    }
    private void begin(MotionEvent e) {
        pointer = e.getPointerId(0); downX = e.getX(); downY = e.getY(); startOffset = offset;
        dragging = false; vertical = false;
        if (vt != null) vt.recycle(); vt = VelocityTracker.obtain(); vt.addMovement(e);
    }
    private void track(MotionEvent e) { if (vt != null) vt.addMovement(e); }
    private void end() { dragging = false; vertical = false; pointer = -1; if (vt != null) { vt.recycle(); vt = null; } }
}
