package dev.glance.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import dev.glance.data.Images;
import org.json.*;

/**
 * Favourites from iCloud Photos, like the Photos app: a tight square grid (recycled cells, thumbnails
 * made on the Mac), tap for full screen. In full screen: tap the left/right third for previous/next,
 * the middle to close. "Slideshow" starts the idle slideshow.
 */
public class PhotosPage extends Page {
    private final Images images;
    private final TextView title, count, empty;
    private final GridView grid;
    private final FrameLayout viewer; private final ImageView big; private final TextView pos;
    private JSONArray photos = new JSONArray();
    private int cell = 240, cols = 5, open = -1;
    private final BaseAdapter adapter = new BaseAdapter() {
        public int getCount() { return photos.length(); }
        public Object getItem(int i) { return photos.optJSONObject(i); }
        public long getItemId(int i) { return i; }
        public View getView(final int i, View v, ViewGroup parent) {
            ImageView iv = (ImageView) v;
            if (iv == null) { iv = new ImageView(getContext()); iv.setScaleType(ImageView.ScaleType.CENTER_CROP); iv.setBackgroundColor(0xFF1C1C1E); }
            iv.setLayoutParams(new AbsListView.LayoutParams(cell, cell));
            final String u = photos.optJSONObject(i).optString("url") + "?w=240";   // one size, so the offline copy matches
            iv.setTag(u); iv.setImageBitmap(null);
            final ImageView target = iv;
            images.load(u, cell, cell, b -> { if (u.equals(target.getTag())) target.setImageBitmap(b); });   // recycled cell may now show another photo
            return iv;
        }
    };

    public PhotosPage(Context c, Actions a, Images images) {
        super(c, a, 0xFF000000);
        this.images = images;
        title = UI.text(c, 46, Theme.semibold(), Theme.TEXT); title.setText("Favorites"); addView(title);
        count = UI.text(c, 18, Theme.medium(), 0xFF8E8E93); addView(count);
        TextView show = UI.text(c, 17, Theme.semibold(), Theme.TEXT); show.setText("Slideshow"); show.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(22); g.setColor(0xFF2C2C2E); show.setBackground(g);
        addView(show, UI.at(140, 44, 0, 0)); slideshow = show;
        Motion.pressable(show, () -> { try { act.command(new JSONObject().put("type", "slideshow")); } catch (JSONException ignored) {} });
        grid = new GridView(c);
        grid.setStretchMode(GridView.NO_STRETCH); grid.setHorizontalSpacing(4); grid.setVerticalSpacing(4);
        grid.setVerticalScrollBarEnabled(false); grid.setOverScrollMode(OVER_SCROLL_NEVER); grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((p, v, i, id) -> show(i));
        addView(grid);
        empty = UI.text(c, 22, Theme.regular(), 0xFF8E8E93); empty.setGravity(Gravity.CENTER); empty.setSingleLine(false); empty.setMaxLines(3);
        empty.setText("Favourite photos on your iPhone (the heart) appear here."); addView(empty);

        viewer = new FrameLayout(c); viewer.setBackgroundColor(0xFF000000); viewer.setVisibility(GONE);
        big = new ImageView(c); big.setScaleType(ImageView.ScaleType.FIT_CENTER); viewer.addView(big, new LayoutParams(-1, -1));
        pos = UI.text(c, 15, Theme.medium(), 0xB3FFFFFF); viewer.addView(pos, new LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL) {{ topMargin = 22; }});
        viewer.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() != MotionEvent.ACTION_UP) return true;
            float x = e.getX() / v.getWidth();
            if (x < .3f) step(-1); else if (x > .7f) step(1); else close();
            return true;
        });
        addView(viewer, new LayoutParams(-1, -1));
    }
    private final View slideshow;

    @Override protected void layout(int w, int h) {
        cols = w > h ? 5 : 3;
        int gw = w - 96;
        cell = (gw - 4 * (cols - 1)) / cols;
        grid.setNumColumns(cols); grid.setColumnWidth(cell);
        put(title, 48, 40, -2, -2); put(count, 50, 100, -2, -2); put(slideshow, w - 48 - 140, 52, 140, 44);
        put(grid, 48, 140, cols * cell + (cols - 1) * 4, h - 140 - 66);
        put(empty, 0, h / 2 - 30, w, -2);
        adapter.notifyDataSetChanged();
    }
    @Override protected String signature(JSONObject f) { return part(f, "photos"); }
    @Override protected void bind(JSONObject f) {
        JSONArray p = f.optJSONArray("photos");
        photos = p == null ? new JSONArray() : p;
        count.setText(photos.length() == 0 ? "" : photos.length() + " photos · iCloud Photos");
        empty.setVisibility(photos.length() == 0 ? VISIBLE : GONE);
        adapter.notifyDataSetChanged();
    }

    private void show(int i) {
        open = i; load();
        viewer.setVisibility(VISIBLE); viewer.setAlpha(0f); big.setScaleX(.94f); big.setScaleY(.94f);
        viewer.animate().alpha(1f).setDuration(Theme.T_BASE).setInterpolator(Theme.EASE).withLayer().start();
        big.animate().scaleX(1f).scaleY(1f).setDuration(Theme.T_BASE).setInterpolator(Theme.EASE).start();
    }
    private void step(int d) { if (photos.length() == 0) return; open = (open + d + photos.length()) % photos.length(); load(); }
    private void load() {
        pos.setText((open + 1) + " of " + photos.length());
        final String u = photos.optJSONObject(open).optString("url");
        big.setTag(u);
        images.load(u, getWidth(), getHeight(), b -> { if (u.equals(big.getTag())) big.setImageBitmap(b); });
    }
    private void close() {
        open = -1;
        viewer.animate().alpha(0f).setDuration(Theme.T_FAST + 60).setInterpolator(Theme.EASE).withLayer().withEndAction(() -> { viewer.setVisibility(GONE); big.setImageBitmap(null); }).start();
    }
    @Override public void onHidden() { if (open >= 0) { viewer.setVisibility(GONE); big.setImageBitmap(null); open = -1; } }
}
