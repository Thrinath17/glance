package dev.glance.ui;

import android.content.Context;
import android.widget.FrameLayout;
import org.json.JSONObject;

/** A full-screen app page in the pager. Pages are opaque (their own app look) except Home. */
public abstract class Page extends FrameLayout {
    public interface Actions { void command(JSONObject cmd); void go(int page); void fetch(String path, dev.glance.data.FeedClient.Result r); }
    protected final Actions act;
    private String sig = "";
    public Page(Context c, Actions a, int bg) { super(c); act = a; if (bg != 0) setBackgroundColor(bg); }
    /** Re-bind only when the part of the feed this page shows has changed (no needless rebuilds). */
    public final void update(JSONObject feed) {
        last = feed;
        String s = signature(feed);
        if (s.equals(sig)) return;
        sig = s;
        bind(feed);
    }
    protected abstract String signature(JSONObject feed);
    protected abstract void bind(JSONObject feed);
    protected int pw = 1280, ph = 800;
    protected boolean portrait() { return ph > pw; }
    private boolean laidOut;
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        super.onSizeChanged(w, h, ow, oh);
        if (laidOut && w == pw && h == ph) return;           // already laid out for this shape (rotation path)
        layoutFor(w, h, true);
    }
    /** Lay out for a screen shape. Called on rotation before the first frame, so nothing reflows on screen.
     *  The visible page rebinds at once; off-screen pages rebind when the UI is idle. */
    public final void layoutFor(final int w, final int h, boolean now) {
        laidOut = true; pw = w; ph = h;
        layout(w, h); sig = "";
        if (last == null) return;
        if (now) update(last); else postDelayed(() -> { if (sig.isEmpty()) update(last); }, 600);
    }
    /** Position children for this screen shape (landscape 1280×800 or portrait 800×1280). */
    protected void layout(int w, int h) {}
    private JSONObject last;
    protected JSONObject lastFeed() { return last; }
    public final void remember(JSONObject f) { last = f; }
    protected static void put(android.view.View v, int x, int y, int w, int h) {
        LayoutParams lp = new LayoutParams(w, h); lp.leftMargin = x; lp.topMargin = y; v.setLayoutParams(lp);
    }
    public void onShown() {}
    public void onHidden() {}
    protected static String part(JSONObject f, String k) { Object o = f.opt(k); return o == null ? "" : o.toString(); }
}
