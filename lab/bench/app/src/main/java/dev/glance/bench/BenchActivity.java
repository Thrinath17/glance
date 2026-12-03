package dev.glance.bench;

import android.animation.*;
import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.*;
import android.view.animation.*;
import android.webkit.*;
import android.widget.*;
import org.mozilla.geckoview.*;

public class BenchActivity extends Activity {
    static final String T = "GBENCH";
    String mode;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        mode = getIntent().getStringExtra("mode");
        if (mode == null) mode = "native";
        Log.i(T, "start mode=" + mode);
        if (mode.equals("webview")) webview();
        else if (mode.equals("gecko")) gecko();
        else nativeScene();
    }

    void report(String r) { Log.i(T, "mode=" + mode + " " + r); }

    void webview() {
        WebView w = new WebView(this);
        w.getSettings().setJavaScriptEnabled(true);
        w.setWebChromeClient(new WebChromeClient() {
            @Override public void onReceivedTitle(WebView v, String t) { if (t.startsWith("RESULT")) report(t); }
        });
        setContentView(w);
        w.loadUrl("file:///android_asset/bench.html");
    }

    void gecko() {
        GeckoView v = new GeckoView(this);
        GeckoRuntime rt = GeckoRuntime.create(this);
        GeckoSession s = new GeckoSession();
        s.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override public void onTitleChange(GeckoSession ss, String t) { if (t != null && t.startsWith("RESULT")) report(t); }
        });
        s.open(rt);
        v.setSession(s);
        setContentView(v);
        s.loadUri("resource://android/assets/bench.html");
    }

    void nativeScene() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xff0b0d12);
        View p1 = grad(0xff1d2b64, 0xff7a3b69, 0xfff8cdda, GradientDrawable.Orientation.TL_BR);
        View p2 = grad(0xff0f3443, 0xff34e89e, 0xffe0f7ef, GradientDrawable.Orientation.BR_TL);
        root.addView(p1, new FrameLayout.LayoutParams(-1, -1));
        root.addView(p2, new FrameLayout.LayoutParams(-1, -1));
        final TextView clock = new TextView(this);
        clock.setTextColor(0xfff2f2f5); clock.setTextSize(TypedValueSp(150)); clock.setText("10:42");
        clock.setTypeface(android.graphics.Typeface.create("sans-serif-light", 0));
        FrameLayout.LayoutParams cl = new FrameLayout.LayoutParams(-2, -2); cl.leftMargin = 64; cl.topMargin = 40;
        root.addView(clock, cl);
        setContentView(root);

        hw(p1); hw(p2);
        ObjectAnimator kbx = ObjectAnimator.ofFloat(p1, "scaleX", 1f, 1.08f), kby = ObjectAnimator.ofFloat(p1, "scaleY", 1f, 1.08f);
        for (ObjectAnimator a : new ObjectAnimator[]{kbx, kby}) { a.setDuration(6000); a.setRepeatCount(-1); a.setRepeatMode(ValueAnimator.REVERSE); a.setInterpolator(new AccelerateDecelerateInterpolator()); a.start(); }
        ObjectAnimator fade = ObjectAnimator.ofFloat(p2, "alpha", 0f, 0f, 1f, 1f, 0f);
        fade.setDuration(6000); fade.setRepeatCount(-1); fade.start();
        for (int i = 0; i < 5; i++) {
            View c = new View(this);
            GradientDrawable g = new GradientDrawable(); g.setColor(0x24ffffff); g.setCornerRadius(16);
            c.setBackground(g);
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(520, 72); lp.leftMargin = 64; lp.topMargin = 300 + 88 * i;
            root.addView(c, lp); hw(c);
            PropertyValuesHolder ty = PropertyValuesHolder.ofKeyframe("translationY", Keyframe.ofFloat(0, 24), Keyframe.ofFloat(.25f, 0), Keyframe.ofFloat(.75f, 0), Keyframe.ofFloat(1, -12));
            PropertyValuesHolder al = PropertyValuesHolder.ofKeyframe("alpha", Keyframe.ofFloat(0, 0), Keyframe.ofFloat(.25f, 1), Keyframe.ofFloat(.75f, 1), Keyframe.ofFloat(1, 0));
            ObjectAnimator a = ObjectAnimator.ofPropertyValuesHolder(c, ty, al);
            a.setDuration(2400); a.setRepeatCount(-1); a.setStartDelay(120 * i); a.setInterpolator(new DecelerateInterpolator(2)); a.start();
        }
        final android.os.Handler h = new android.os.Handler();
        h.post(new Runnable() { public void run() { java.util.Calendar x = java.util.Calendar.getInstance();
            clock.setText(String.format("%d:%02d:%02d", x.get(11), x.get(12), x.get(13))); h.postDelayed(this, 1000); } });

        final long[] st = {0, 0}; final java.util.ArrayList<Float> d = new java.util.ArrayList<>();
        Choreographer.getInstance().postFrameCallback(new Choreographer.FrameCallback() {
            public void doFrame(long t) {
                if (st[0] == 0) st[0] = t;
                if (st[1] != 0 && t - st[0] > 2_000_000_000L) d.add((t - st[1]) / 1e6f);
                st[1] = t;
                if (t - st[0] < 12_000_000_000L) Choreographer.getInstance().postFrameCallback(this);
                else { float s = 0, w = 0; int j = 0; for (float v : d) { s += v; if (v > 20) j++; if (v > w) w = v; }
                    report(String.format("RESULT fps=%.1f jank%%=%.1f worst=%.0fms frames=%d", 1000 * d.size() / s, 100f * j / d.size(), w, d.size())); }
            }
        });
    }
    float TypedValueSp(float px) { return px / getResources().getDisplayMetrics().scaledDensity; }
    void hw(View v) { v.setLayerType(View.LAYER_TYPE_HARDWARE, null); }
    View grad(int a, int b, int c, GradientDrawable.Orientation o) {
        View v = new View(this); v.setBackground(new GradientDrawable(o, new int[]{a, b, c})); return v;
    }
}
