package dev.glance.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.widget.*;
import dev.glance.data.Images;
import org.json.JSONArray;
import java.util.*;

/** Idle photo mode: slow Ken Burns with 1.6 s crossfades, a small clock chip in the corner. */
public class PhotoView extends FrameLayout {
    private final ImageView a, b; private ImageView front;
    private final TextView chip; private final Images images;
    private final List<String> urls = new ArrayList<>(); private int idx; private boolean running;
    private final Random rnd = new Random();

    public PhotoView(Context c, Images images) {
        super(c); this.images = images;
        setBackgroundColor(Theme.BG);
        a = layer(c); b = layer(c); front = a;
        addView(b, new LayoutParams(-1, -1)); addView(a, new LayoutParams(-1, -1));
        android.view.View shade = new android.view.View(c);
        shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0x99000000, 0x00000000}));
        addView(shade, new LayoutParams(-1, 220, Gravity.BOTTOM));
        chip = UI.text(c, Theme.TITLE, Theme.light(), Theme.TEXT);
        LayoutParams lp = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT); lp.leftMargin = Theme.MARGIN; lp.bottomMargin = 44; addView(chip, lp);
        setVisibility(GONE);
    }
    private ImageView layer(Context c) { ImageView v = new ImageView(c); v.setScaleType(ImageView.ScaleType.CENTER_CROP); v.setLayerType(LAYER_TYPE_HARDWARE, null); return v; }

    public boolean hasPhotos() { return !urls.isEmpty(); }
    public void setPhotos(JSONArray p) {
        urls.clear();
        for (int i = 0; p != null && i < p.length(); i++) urls.add(p.optJSONObject(i).optString("url"));
        Collections.shuffle(urls, rnd);
    }
    public void tick() { Calendar c = Calendar.getInstance(); chip.setText(UI.clock12(c) + "  " + UI.ampm(c)); }

    public void start() { if (running || urls.isEmpty()) return; running = true; tick(); next(); }
    public void stop() { running = false; removeCallbacks(advance); a.animate().cancel(); b.animate().cancel(); }
    private final Runnable advance = this::next;
    private void next() {
        if (!running || urls.isEmpty()) return;
        String u = urls.get(idx++ % urls.size());
        images.load(u, 1280, 800, bmp -> {
            if (!running) return;
            if (bmp == null) { postDelayed(advance, 1000); return; }
            final ImageView in = front == a ? b : a, out = front;
            in.setImageBitmap(bmp); in.bringToFront(); chip.bringToFront();
            in.setAlpha(0f);
            float s0 = 1.0f + rnd.nextFloat() * .04f, s1 = 1.10f + rnd.nextFloat() * .05f;
            float dx = (rnd.nextFloat() - .5f) * 60, dy = (rnd.nextFloat() - .5f) * 40;
            in.setScaleX(s0); in.setScaleY(s0); in.setTranslationX(-dx / 2); in.setTranslationY(-dy / 2);
            android.animation.ObjectAnimator fade = android.animation.ObjectAnimator.ofFloat(in, "alpha", 0f, 1f);
            fade.setDuration(1600); fade.setInterpolator(Theme.EASE_INOUT); fade.start();
            in.animate().scaleX(s1).scaleY(s1).translationX(dx / 2).translationY(dy / 2).setDuration(14000).setInterpolator(new android.view.animation.LinearInterpolator()).start();
            out.animate().cancel();
            postDelayed(advance, 12000);
        });
    }
}
