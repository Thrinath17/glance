package dev.glance.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.view.Gravity;
import android.widget.*;
import dev.glance.data.Images;
import org.json.JSONArray;
import java.util.*;

/**
 * Idle slideshow. Every photo is shown whole (fit, never cropped or zoomed), whatever its shape;
 * the space around it is filled with a soft, dimmed blur of the same photo that drifts slowly
 * (the Apple Photos look). 1.6 s crossfades, a new photo every 12 s, a small clock in the corner.
 */
public class PhotoView extends FrameLayout {
    /** One photo: blurred fill behind, the real photo fitted on top. */
    static class Slide extends FrameLayout {
        final ImageView fill, photo;
        Slide(Context c) {
            super(c);
            setBackgroundColor(0xFF000000);
            fill = new ImageView(c); fill.setScaleType(ImageView.ScaleType.CENTER_CROP); fill.setAlpha(.55f);
            photo = new ImageView(c); photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            addView(fill, new LayoutParams(-1, -1)); addView(photo, new LayoutParams(-1, -1));
            fill.setLayerType(LAYER_TYPE_HARDWARE, null);    // its slow drift only moves a texture
        }
        void set(Bitmap b) { photo.setImageBitmap(b); fill.setImageBitmap(Images.soft(b)); }
    }
    private final Slide a, b; private Slide front;
    private final TextView chip; private final Images images;
    private final List<String> urls = new ArrayList<>(); private int idx; private boolean running;
    private final Random rnd = new Random();

    public PhotoView(Context c, Images images) {
        super(c); this.images = images;
        setBackgroundColor(Theme.BG);
        a = new Slide(c); b = new Slide(c); front = a;
        addView(b, new LayoutParams(-1, -1)); addView(a, new LayoutParams(-1, -1));
        android.view.View shade = new android.view.View(c);
        shade.setBackground(new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP, new int[]{0x99000000, 0x00000000}));
        addView(shade, new LayoutParams(-1, 220, Gravity.BOTTOM));
        chip = UI.text(c, Theme.TITLE, Theme.light(), Theme.TEXT);
        LayoutParams lp = new LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.LEFT); lp.leftMargin = Theme.MARGIN; lp.bottomMargin = 44; addView(chip, lp);
        setVisibility(GONE);
    }

    public boolean hasPhotos() { return !urls.isEmpty(); }
    public void setPhotos(JSONArray p) {
        List<String> n = new ArrayList<>();
        for (int i = 0; p != null && i < p.length(); i++) n.add(p.optJSONObject(i).optString("url"));
        if (new HashSet<>(n).equals(new HashSet<>(urls))) return;   // same set: keep the current shuffle
        urls.clear(); urls.addAll(n);
        Collections.shuffle(urls, rnd);
    }
    public void tick() { Calendar c = Calendar.getInstance(); chip.setText(UI.clock12(c) + "  " + UI.ampm(c)); }

    public void start() { if (running || urls.isEmpty()) return; running = true; tick(); next(); }
    public void stop() { running = false; removeCallbacks(advance); a.animate().cancel(); b.animate().cancel(); a.fill.animate().cancel(); b.fill.animate().cancel(); }
    private final Runnable advance = this::next;
    private void next() {
        if (!running || urls.isEmpty()) return;
        String u = urls.get(idx++ % urls.size());
        int w = Math.max(getWidth(), 800), h = Math.max(getHeight(), 800);
        images.load(u, w, h, bmp -> {
            if (!running) return;
            if (bmp == null) { postDelayed(advance, 1000); return; }
            final Slide in = front == a ? b : a;
            in.set(bmp); in.bringToFront(); chip.bringToFront();
            in.setAlpha(0f);
            in.animate().alpha(1f).setDuration(1600).setInterpolator(Theme.EASE_INOUT).withLayer().start();
            // Only the blurred fill drifts; the photo itself stays whole and still.
            float s1 = 1.12f + rnd.nextFloat() * .06f;
            in.fill.setScaleX(1.05f); in.fill.setScaleY(1.05f);
            in.fill.animate().scaleX(s1).scaleY(s1).setDuration(14000).setInterpolator(new android.view.animation.LinearInterpolator()).start();
            front = in;
            postDelayed(advance, 12000);
        });
    }
}
