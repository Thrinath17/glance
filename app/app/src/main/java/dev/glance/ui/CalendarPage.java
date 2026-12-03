package dev.glance.ui;

import android.content.Context;
import android.graphics.*;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.util.*;

/** Apple Calendar's day view: an hour timeline with your real events in their calendar colours, plus tomorrow. */
public class CalendarPage extends Page {
    static final int BG = 0xFF000000, LINE = 0xFF2C2C2E, MUTED = 0xFF8E8E93, NOW = 0xFFFF453A;
    private final TextView title, sub, empty, tmTitle;
    private final Timeline tl;
    private final LinearLayout tomorrow;

    public CalendarPage(Context c, Actions a) {
        super(c, a, BG);
        title = UI.text(c, 46, Theme.medium(), Theme.TEXT); addView(title, UI.at(-2, -2, 64, 52));
        sub = UI.text(c, 22, Theme.regular(), NOW); addView(sub, UI.at(-2, -2, 66, 112));
        tl = new Timeline(c); addView(tl, UI.at(820, 548, 64, 160));
        tmTitle = UI.label(c, "Tomorrow", MUTED); addView(tmTitle, UI.at(-2, -2, 932, 170));
        tomorrow = UI.col(c); addView(tomorrow, UI.at(1280 - 64 - 932, -2, 932, 204));
        empty = UI.text(c, 22, Theme.regular(), MUTED); empty.setBackgroundColor(BG); empty.setPadding(16, 6, 16, 6); addView(empty, UI.at(-2, -2, 168, 300));
    }
    @Override protected void layout(int w, int h) {
        if (w > h) { put(tl, 64, 160, 820, 548); put(tmTitle, 932, 170, -2, -2); put(tomorrow, 932, 204, w - 64 - 932, -2); put(empty, 168, 300, -2, -2); }
        else { put(tl, 64, 170, w - 128, 700); put(tmTitle, 64, 912, -2, -2); put(tomorrow, 64, 946, w - 128, -2); put(empty, 168, 330, -2, -2); }
    }
    @Override protected String signature(JSONObject f) { return part(f, "events") + (System.currentTimeMillis() / 300000); }
    @Override protected void bind(JSONObject f) {
        Calendar now = Calendar.getInstance();
        title.setText(new java.text.SimpleDateFormat("EEEE", Locale.US).format(now.getTime()));
        sub.setText(new java.text.SimpleDateFormat("MMMM d, yyyy", Locale.US).format(now.getTime()));
        JSONArray ev = f.optJSONArray("events");
        boolean loading = f.optJSONArray("stale") != null && f.optJSONArray("stale").toString().contains("calendar") && (ev == null || ev.length() == 0);
        List<JSONObject> today = new ArrayList<>(), tm = new ArrayList<>();
        int d0 = now.get(Calendar.DAY_OF_YEAR);
        for (int i = 0; ev != null && i < ev.length(); i++) {
            JSONObject e = ev.optJSONObject(i);
            Calendar s = Calendar.getInstance(); s.setTimeInMillis(UI.parse(e.optString("start")));
            if (e.optBoolean("allDay") || s.get(Calendar.DAY_OF_YEAR) == d0) { if (s.get(Calendar.DAY_OF_YEAR) <= d0) today.add(e); else tm.add(e); }
            else tm.add(e);
        }
        tl.set(today);
        empty.setVisibility(today.isEmpty() ? VISIBLE : GONE);
        empty.setText(loading ? "Loading your calendar…" : "No more events today");
        tomorrow.removeAllViews();
        for (int i = 0; i < Math.min(6, tm.size()); i++) {
            JSONObject e = tm.get(i);
            LinearLayout r = UI.row(getContext());
            View bar = new View(getContext()); bar.setBackgroundColor(color(e)); r.addView(bar, UI.lp(4, 52));
            LinearLayout t = UI.col(getContext());
            TextView n = UI.text(getContext(), 20, Theme.medium(), Theme.TEXT); n.setText(e.optString("title")); t.addView(n);
            TextView w = UI.text(getContext(), 16, Theme.regular(), MUTED); w.setText(e.optBoolean("allDay") ? "All day" : UI.hma(UI.parse(e.optString("start")))); t.addView(w, UI.lp(-2, -2, 4));
            r.addView(t, UI.lpl(-1, -2, 14));
            tomorrow.addView(r, UI.lp(-1, -2, i == 0 ? 0 : 18));
        }
        if (tm.isEmpty()) { TextView n = UI.text(getContext(), 20, Theme.regular(), MUTED); n.setText("Nothing scheduled"); tomorrow.addView(n); }
    }
    static int color(JSONObject e) {
        String c = e.optString("color", "");
        if (c.startsWith("#")) try { return Color.parseColor(c); } catch (Exception ignored) {}
        int[] pal = {0xFF0A84FF, 0xFF30D158, 0xFFFF9F0A, 0xFFBF5AF2, 0xFFFF375F, 0xFF64D2FF};
        return pal[Math.abs(e.optString("calendar").hashCode()) % pal.length];
    }
    /** Hours from now−1h, 10 hours tall; events as tinted blocks with a solid edge; red now-line. */
    static class Timeline extends View {
        List<JSONObject> ev = new ArrayList<>(); final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF r = new RectF();
        Timeline(Context c) { super(c); }
        void set(List<JSONObject> e) { ev = e; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            Calendar k = Calendar.getInstance(); long now = k.getTimeInMillis();
            k.set(Calendar.MINUTE, 0); k.set(Calendar.SECOND, 0); k.set(Calendar.MILLISECOND, 0); k.add(Calendar.HOUR_OF_DAY, -1);
            long t0 = k.getTimeInMillis(); int hours = 7; float top = 12; float H = (getHeight() - top * 2) / (float) hours, x0 = 92, W = getWidth();
            c.save(); c.translate(0, top);
            p.setTypeface(Theme.regular()); p.setTextSize(15); p.setTextAlign(Paint.Align.RIGHT);
            for (int i = 0; i <= hours; i++) {
                float y = i * H; p.setColor(LINE); p.setStrokeWidth(1); c.drawLine(x0, y, W, y, p);
                Calendar h = Calendar.getInstance(); h.setTimeInMillis(t0 + i * 3600_000L);
                int hr = h.get(Calendar.HOUR); if (hr == 0) hr = 12;
                p.setColor(MUTED); c.drawText(hr + (h.get(Calendar.AM_PM) == 0 ? " AM" : " PM"), x0 - 14, y + 5, p);
            }
            for (JSONObject e : ev) {
                if (e.optBoolean("allDay")) continue;
                long s = UI.parse(e.optString("start")), en = UI.parse(e.optString("end"));
                float y1 = (s - t0) / 3600_000f * H, y2 = (en - t0) / 3600_000f * H;
                if (y2 < 0 || y1 > hours * H) continue;
                y1 = Math.max(1, y1); y2 = Math.min(hours * H, Math.max(y1 + 28, y2));
                int col = color(e);
                r.set(x0 + 8, y1 + 1, W - 4, y2 - 1);
                p.setColor(Theme.alpha(col, .28f)); c.drawRoundRect(r, 6, 6, p);
                p.setColor(col); c.drawRect(x0 + 8, y1 + 1, x0 + 12, y2 - 1, p);
                p.setTextAlign(Paint.Align.LEFT); p.setColor(Theme.TEXT); p.setTypeface(Theme.medium()); p.setTextSize(18);
                c.drawText(e.optString("title"), x0 + 24, y1 + 24, p);
                if (y2 - y1 > 48) { p.setTypeface(Theme.regular()); p.setTextSize(15); p.setColor(Theme.alpha(Theme.TEXT, .75f)); c.drawText(UI.hm(s) + " – " + UI.hma(en) + (e.isNull("location") ? "" : "  ·  " + e.optString("location")), x0 + 24, y1 + 46, p); }
                p.setTextAlign(Paint.Align.RIGHT); p.setTypeface(Theme.regular()); p.setTextSize(15);
            }
            float yn = (now - t0) / 3600_000f * H;
            p.setColor(NOW); p.setStrokeWidth(2); c.drawLine(x0, yn, W, yn, p); c.drawCircle(x0, yn, 5, p);
            c.restore();
        }
    }
}
