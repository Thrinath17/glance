package dev.glance.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.View;
import android.widget.ImageView;

/**
 * The wallpaper: a live Earth lit by the real sun. Both orientations are rendered every 5 minutes off
 * the UI thread (and each refreshes the frosted Material), so a rotation swaps instantly. It's one static
 * opaque texture: one blend per frame while visible, nothing at all while idle or covered.
 */
public class AmbientView extends ImageView {
    private final EarthRenderer earth = new EarthRenderer();
    private final Handler io, ui = new Handler();
    private final java.io.File dir;
    private volatile Bitmap land, port;
    private boolean started;
    private long previewOffsetMs = 0;
    public interface Listener { void wallpaperChanged(); }
    private Listener listener;

    public AmbientView(Context c) {
        super(c);
        setScaleType(ScaleType.FIT_XY);
        setBackgroundColor(0xFF000000);
        setLayerType(View.LAYER_TYPE_HARDWARE, null);
        dir = new java.io.File(c.getExternalFilesDir(null), "earth");
        HandlerThread t = new HandlerThread("earth", android.os.Process.THREAD_PRIORITY_BACKGROUND); t.start(); io = new Handler(t.getLooper());
    }
    public void setListener(Listener l) { listener = l; }
    public void setHome(final double lat, final double lon) { io.post(() -> earth.setHome(lat, lon)); }
    public void preview(final double hours) { io.post(() -> { previewOffsetMs = (long) (hours * 3600_000); renderNow(); }); }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (started) return; started = true;
        io.post(() -> { earth.load(dir); renderNow(); });
    }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); showCurrent(); }

    private final Runnable rerender = this::renderNow;
    private void renderNow() {
        io.removeCallbacks(rerender);
        if (earth.ready()) {
            long t = System.currentTimeMillis() + previewOffsetMs;
            boolean landFirst = getWidth() == 0 || getWidth() > getHeight();   // the visible one first
            for (int k = 0; k < 2; k++) {
                boolean l = (k == 0) == landFirst;
                Bitmap b = earth.render(t, l, null);
                Material.update(b);
                if (l) land = b; else port = b;
                ui.post(this::showCurrent);
            }
        }
        io.postDelayed(rerender, 5 * 60_000);
    }
    private Bitmap shown;
    private void showCurrent() {
        Bitmap b = getWidth() >= getHeight() ? land : port;
        if (b == null || b == shown) return;
        boolean first = shown == null;
        shown = b;
        setImageBitmap(b);
        if (first) { setAlpha(0f); animate().alpha(1f).setDuration(Theme.T_SLOW * 2).setInterpolator(Theme.EASE_INOUT).start(); }
        if (listener != null) listener.wallpaperChanged();
    }
    // kept for callers
    public void setPhase(String p, boolean animate) {}
    public void setDim(float d, boolean animate) {}
    public void setDrifting(boolean on) {}
}
