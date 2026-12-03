package dev.glance.ui;

import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.View;

/** Shared motion helpers: enter/exit, press feedback. Only alpha/translation/scale (DESIGN.md §6). */
public final class Motion {
    private Motion() {}

    public static void enter(View v, long delay) {
        v.animate().cancel();
        v.setAlpha(0f); v.setTranslationY(24f);
        v.animate().alpha(1f).translationY(0f).setStartDelay(delay).setDuration(Theme.T_BASE).setInterpolator(Theme.EASE).withLayer().start();
    }
    public static void exit(final View v, final Runnable after) {
        v.animate().cancel();
        v.animate().alpha(0f).translationY(-12f).setStartDelay(0).setDuration((long) (Theme.T_BASE * .7f)).setInterpolator(Theme.EASE).withLayer()
                .withEndAction(after).start();
    }
    public static void fadeTo(View v, float a, long d) { v.animate().cancel(); v.animate().alpha(a).setStartDelay(0).setDuration(d).setInterpolator(Theme.EASE_INOUT).withLayer().start(); }

    /** Scale-down press feedback that never blocks the click. */
    @SuppressLint("ClickableViewAccessibility")
    public static void pressable(final View v, final Runnable onClick) {
        v.setOnTouchListener((view, e) -> {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(.97f).scaleY(.97f).setDuration(Theme.T_PRESS).setInterpolator(Theme.EASE).start();
                    if (view.getBackground() instanceof GlassDrawable) ((GlassDrawable) view.getBackground()).setPressed(true);
                    return true;
                case MotionEvent.ACTION_UP:
                    release(view);
                    if (e.getX() >= 0 && e.getY() >= 0 && e.getX() <= view.getWidth() && e.getY() <= view.getHeight() && onClick != null) onClick.run();
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    release(view); return true;
            }
            return true;
        });
    }
    private static void release(View view) {
        view.animate().scaleX(1f).scaleY(1f).setDuration(Theme.T_FAST).setInterpolator(Theme.EASE).start();
        if (view.getBackground() instanceof GlassDrawable) ((GlassDrawable) view.getBackground()).setPressed(false);
    }
}
