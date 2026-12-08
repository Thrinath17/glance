package dev.glance.ui;

import android.content.Context;
import android.graphics.*;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.*;
import java.util.*;

/**
 * Home, like an iPad lock screen: date and a big clock, a platter (Now Playing, or today's workout),
 * and frosted widgets (Weather, Up Next, Reminders) over the live Earth. Lays itself out for
 * landscape and portrait; binds only what changed.
 */
public class HomeView extends FrameLayout {
    private final Cards.Actions act;
    private final dev.glance.data.Images images;
    private final TextView date, status;
    private final ClockView clock;
    private final Platter platter;
    private final WeatherWidget weather;
    private final UpNextWidget upNext;
    private final RemindersWidget reminders;
    private JSONObject feed;
    private String sig = "";
    private int accent = Theme.TEXT;

    public HomeView(Context c, Cards.Actions act, dev.glance.data.Images images) {
        super(c);
        this.act = act; this.images = images;
        date = UI.text(c, 26, Theme.semibold(), Theme.alpha(Theme.TEXT, .85f)); addView(date);
        clock = new ClockView(c, 184); addView(clock);
        platter = new Platter(c); addView(platter);
        weather = new WeatherWidget(c); addView(weather);
        upNext = new UpNextWidget(c); addView(upNext);
        reminders = new RemindersWidget(c); addView(reminders);
        status = UI.text(c, Theme.LABEL, Theme.medium(), Theme.TEXT_3); addView(status);
        Motion.pressable(upNext, act::openAgenda);
        Motion.pressable(reminders, act::openTodos);
        Motion.pressable(platter, () -> { if (platter.music) act.openMusic(); else act.openSteady(); });
        tick(false);
    }

    private int lw = -1, lh = -1;
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); if (w != lw || h != lh) layoutFor(w, h); }
    /** Lay out for a screen shape; called on rotation before the first frame is drawn. */
    public void layoutFor(int w, int h) {
        lw = w; lh = h;
        boolean land = w > h;
        if (land) {
            int lx = 64, lw = 560, rx = 664, rw = w - 64 - rx, sm = (rw - 24) / 2;
            put(date, lx, 136, lw, -2);
            clock.setSize(184); put(clock, lx - 6, 186, lw, -2);
            put(platter, lx, 410, lw, 150);
            put(weather, rx, 118, rw, 264);
            put(upNext, rx, 406, sm, sm);
            put(reminders, rx + sm + 24, 406, sm, sm);
            put(status, lx, h - 64, lw, -2);
        } else {
            int x = 64, cw = w - 128, sm = (cw - 24) / 2;
            put(date, x, 92, cw, -2);
            clock.setSize(196); put(clock, x - 6, 142, cw, -2);
            put(platter, x, 352, cw, 150);
            put(weather, x, 526, cw, 300);
            put(upNext, x, 850, sm, sm);
            put(reminders, x + sm + 24, 850, sm, sm);
            put(status, x, h - 64, cw, -2);
        }
        weather.landscape = land;
        if (feed != null) { sig = ""; bind(feed, "", accent); }
    }
    static void put(View v, int x, int y, int w, int h) {
        LayoutParams lp = new LayoutParams(w, h); lp.leftMargin = x; lp.topMargin = y; v.setLayoutParams(lp);
    }

    public void tick(boolean animate) {
        Calendar now = Calendar.getInstance();
        clock.setTime(UI.clock12(now), animate);
        date.setText(UI.dateLine(now));
    }
    public void setOffline(boolean off) { status.setText(off ? UI.spaced("Offline · showing last update") : ""); }

    public void bind(JSONObject f, String phase, int accent) {
        this.feed = f; this.accent = accent;
        String s = String.valueOf(f.opt("weather")) + f.opt("events") + f.opt("todos") + f.opt("gym") + f.opt("steady")
                + musicSig(f.optJSONObject("music")) + (System.currentTimeMillis() / 60000) + Theme.red;
        if (s.equals(sig)) return;           // nothing visible changed: no rebuild, no redraw
        sig = s;
        long now = System.currentTimeMillis();
        JSONObject cfg = f.optJSONObject("config"); weather.cityName = cfg == null ? "" : cfg.optString("city", "");
        weather.bind(f.optJSONObject("weather"));
        upNext.bind(f, now);
        reminders.bind(f.optJSONArray("todos"));
        platter.bind(f, images, now);
    }
    private static String musicSig(JSONObject m) { return m == null ? "" : m.optString("track") + m.optBoolean("isPlaying") + m.optBoolean("connected"); }
    public void rebind() { if (feed != null) bind(feed, "", accent); }
    public void reveal() {}
    /** New wallpaper render: the frosted widgets re-sample it. */
    public void refreshMaterial() { for (View v : new View[]{platter, weather, upNext, reminders}) v.invalidate(); }

    // =================================================================== widgets
    abstract static class Widget extends FrameLayout {
        Widget(Context c) { super(c); setBackground(new Material.Plate(26)); setPadding(24, 20, 24, 20); setWillNotDraw(false); }
    }
    static TextView t(Context c, float size, Typeface f, int color) { return UI.text(c, size, f, color); }
    static void at(FrameLayout p, View v, int x, int y, int w, int h) { LayoutParams lp = new LayoutParams(w, h); lp.leftMargin = x; lp.topMargin = y; if (v.getParent() == null) p.addView(v, lp); else v.setLayoutParams(lp); }

    /** iPad Weather widget (medium): city, big temperature, condition, high/low, hourly, UV and sun. */
    static class WeatherWidget extends Widget {
        boolean landscape = true; String cityName = "";
        final TextView city, temp, cond, hl, uv, sun; final IconView icon; final LinearLayout hours;
        WeatherWidget(Context c) {
            super(c);
            city = t(c, 20, Theme.semibold(), Theme.TEXT); city.setText("");
            temp = t(c, 64, Theme.light(), Theme.TEXT);
            icon = new IconView(c, "sun", 34);
            cond = t(c, 18, Theme.medium(), Theme.TEXT); cond.setGravity(Gravity.RIGHT);
            hl = t(c, 17, Theme.medium(), Theme.TEXT_2); hl.setGravity(Gravity.RIGHT);
            uv = t(c, 15, Theme.medium(), Theme.TEXT_2); uv.setGravity(Gravity.RIGHT);
            sun = t(c, 15, Theme.medium(), Theme.TEXT_2); sun.setGravity(Gravity.RIGHT);
            hours = UI.row(c);
            at(this, city, 0, 0, -2, -2); at(this, temp, 0, 28, -2, -2);
        }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            int iw = w - 48, ih = h - 40;
            post(() -> {
                at(this, icon, iw - 40, 0, 40, 40);
                at(this, cond, iw - 300, 44, 300, -2); at(this, hl, iw - 300, 70, 300, -2);
                at(this, uv, iw - 340, 96, 340, -2); at(this, sun, iw - 340, 118, 340, -2);
                at(this, hours, 0, ih - 82, iw, 82);
            });
        }
        void bind(JSONObject w) {
            if (w == null) return;
            city.setText(cityName);
            temp.setText(w.optInt("temp") + "°");
            icon.setIcon(w.optString("icon", "cloud"));
            cond.setText(w.optString("label"));
            hl.setText("H:" + w.optInt("high") + "°  L:" + w.optInt("low") + "°");
            JSONObject u = w.optJSONObject("uv"), s = w.optJSONObject("sun");
            uv.setText(u == null ? "" : "UV " + u.optInt("value") + " " + u.optString("level") + ("tomorrow".equals(u.optString("when")) ? " tomorrow" : ""));
            sun.setText(s == null ? "" : "Sunrise " + UI.hma(UI.parse(s.optString("sunrise"))) + " · Sunset " + UI.hma(UI.parse(s.optString("sunset"))));
            hours.removeAllViews();
            JSONArray h = w.optJSONArray("hourly");
            int n = h == null ? 0 : Math.min(6, h.length());
            for (int i = 0; i < n; i++) {
                JSONObject x = h.optJSONObject(i);
                LinearLayout col = UI.col(getContext()); col.setGravity(Gravity.CENTER_HORIZONTAL);
                Calendar cal = Calendar.getInstance(); cal.setTimeInMillis(UI.parse(x.optString("t")));
                int hr = cal.get(Calendar.HOUR); if (hr == 0) hr = 12;
                TextView tt = t(getContext(), 14, Theme.medium(), Theme.TEXT_2); tt.setText(i == 0 ? "Now" : hr + (cal.get(Calendar.AM_PM) == 0 ? "AM" : "PM")); col.addView(tt);
                col.addView(new IconView(getContext(), x.optString("icon"), 24), UI.lp(30, 30, 6));
                TextView v = t(getContext(), 16, Theme.medium(), Theme.TEXT); v.setText(x.optInt("temp") + "°"); col.addView(v, UI.lp(-2, -2, 4));
                LinearLayout.LayoutParams lp = UI.lp(0, -2); lp.weight = 1; hours.addView(col, lp);
            }
        }
    }

    /** iPad Calendar widget (small): weekday in red, big date, the next event. */
    static class UpNextWidget extends Widget {
        final TextView day, num, title, time, more; final View bar;
        UpNextWidget(Context c) {
            super(c);
            day = t(c, 15, Theme.semibold(), 0xFFFF453A);
            num = t(c, 46, Theme.light(), Theme.TEXT);
            bar = new View(c);
            title = t(c, 18, Theme.semibold(), Theme.TEXT); title.setSingleLine(false); title.setMaxLines(2);
            time = t(c, 15, Theme.medium(), Theme.TEXT_2);
            more = t(c, 14, Theme.medium(), Theme.TEXT_3);
            at(this, day, 0, 0, -2, -2); at(this, num, 0, 18, -2, -2);
        }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            int iw = w - 48, ih = h - 40;
            post(() -> { at(this, bar, 0, ih - 100, 4, 66); at(this, title, 14, ih - 102, iw - 14, -2); at(this, time, 14, ih - 48, iw - 14, -2); at(this, more, 0, ih - 18, iw, -2); });
        }
        void bind(JSONObject f, long now) {
            Calendar c = Calendar.getInstance();
            day.setText(new java.text.SimpleDateFormat("EEEE", Locale.US).format(c.getTime()).toUpperCase(Locale.US));
            num.setText(String.valueOf(c.get(Calendar.DAY_OF_MONTH)));
            JSONObject e = f.optJSONObject("next");
            JSONArray ev = f.optJSONArray("events");
            if (e != null) {
                long s = UI.parse(e.optString("start"));
                Calendar sc = Calendar.getInstance(); sc.setTimeInMillis(s);
                boolean today = sc.get(Calendar.DAY_OF_YEAR) == c.get(Calendar.DAY_OF_YEAR);
                title.setText(e.optString("title"));
                time.setText((today ? "" : "Tomorrow ") + UI.hma(s) + (s - now < 3600_000 && s > now ? " · " + UI.until(s - now) : ""));
                bar.setBackgroundColor(CalendarPage.color(e)); bar.setVisibility(VISIBLE);
                int rest = ev == null ? 0 : ev.length() - 1;
                more.setText(rest > 0 ? rest + " more event" + (rest == 1 ? "" : "s") : "");
            } else {
                title.setText("No more events today"); time.setText(""); bar.setVisibility(INVISIBLE); more.setText("");
            }
        }
    }

    /** iPad Reminders widget (small): count, then the first three. */
    static class RemindersWidget extends Widget {
        final TextView count, label; final LinearLayout list; final View icon;
        RemindersWidget(Context c) {
            super(c);
            icon = new IconView(c, "list", 20).circle(0xFFFF9F0A);
            count = t(c, 34, Theme.semibold(), Theme.TEXT); count.setGravity(Gravity.RIGHT);
            label = t(c, 15, Theme.semibold(), 0xFFFF9F0A); label.setText("Reminders");
            list = UI.col(c);
            at(this, icon, 0, 0, 36, 36);
        }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            int iw = w - 48;
            post(() -> { at(this, count, iw - 120, -4, 120, -2); at(this, label, 0, 46, iw, -2); at(this, list, 0, 76, iw, h - 40 - 76); });
        }
        void bind(JSONArray t) {
            int n = t == null ? 0 : t.length();
            count.setText(String.valueOf(n));
            list.removeAllViews();
            if (n == 0) { TextView e = t(getContext(), 16, Theme.medium(), Theme.TEXT_2); e.setText("All done"); list.addView(e); return; }
            for (int i = 0; i < Math.min(3, n); i++) {
                JSONObject x = t.optJSONObject(i);
                LinearLayout r = UI.row(getContext());
                r.addView(new RingDot(getContext(), RemindersPage.parse(x.optString("color"), 0xFFFF9F0A)), UI.lp(18, 18));
                TextView tt = t(getContext(), 16, Theme.medium(), x.optBoolean("overdue") ? 0xFFFF6961 : Theme.TEXT); tt.setText(x.optString("title"));
                r.addView(tt, UI.lpl(-1, -2, 10));
                list.addView(r, UI.lp(-1, -2, i == 0 ? 0 : 10));
            }
        }
    }
    static class RingDot extends View {
        final int c; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        RingDot(Context ctx, int c) { super(ctx); this.c = c; p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.8f); }
        @Override protected void onDraw(Canvas cv) { p.setColor(c); cv.drawCircle(getWidth() / 2f, getHeight() / 2f, Math.min(getWidth(), getHeight()) / 2f - 1.5f, p); }
    }

    /** Lock-screen platter: Now Playing when Spotify is playing, otherwise today's steady. workout and the gym nudge. */
    static class Platter extends Widget {
        boolean music;
        final Cards.Rounded art; final IconView tile; final TextView title, sub; final IconView play; final TextView streak; final IconView flame; final LinearLayout streakRow;
        String artUrl = "";
        Platter(Context c) {
            super(c);
            setPadding(22, 22, 22, 22);
            art = new Cards.Rounded(c, 14);
            tile = new IconView(c, "dumbbell", 44).square(0xFFDE1110, 24);
            title = t(c, 24, Theme.semibold(), Theme.TEXT);
            sub = t(c, 17, Theme.medium(), Theme.TEXT_2);
            play = new IconView(c, "pause", 30);
            // Number and flame share one row, centred on each other (no font padding, so the digits sit on the icon's centre line).
            streak = t(c, 30, Theme.semibold(), Theme.TEXT); streak.setIncludeFontPadding(false); streak.setGravity(Gravity.CENTER_VERTICAL);
            flame = new IconView(c, "flame", 26).color(0xFFFF9F0A);
            streakRow = UI.row(c); streakRow.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
            streakRow.addView(streak, new LinearLayout.LayoutParams(-2, -2));
            LinearLayout.LayoutParams fl = new LinearLayout.LayoutParams(30, 30); fl.leftMargin = 6; streakRow.addView(flame, fl);
            Motion.pressable(play, () -> { boolean p = play.icon().equals("pause"); play.setIcon(p ? "play" : "pause"); });
        }
        @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
            super.onSizeChanged(w, h, ow, oh);
            int iw = w - 44, ih = h - 44;
            post(() -> {
                at(this, art, 0, 0, ih, ih); at(this, tile, 0, 0, ih, ih);
                at(this, title, ih + 20, ih / 2 - 34, iw - ih - 20 - 90, -2); at(this, sub, ih + 20, ih / 2 + 6, iw - ih - 20 - 90, -2);
                at(this, play, iw - 64, ih / 2 - 32, 64, 64);
                at(this, streakRow, iw - 140, 0, 140, ih);
            });
        }
        void bind(JSONObject f, dev.glance.data.Images images, long now) {
            JSONObject m = f.optJSONObject("music");
            music = m != null && m.optBoolean("connected") && m.optBoolean("isPlaying") && m.optString("track", "").length() > 0;
            art.setVisibility(music ? VISIBLE : GONE); play.setVisibility(music ? VISIBLE : GONE);
            tile.setVisibility(music ? GONE : VISIBLE); streakRow.setVisibility(music ? GONE : VISIBLE);
            if (music) {
                title.setText(m.optString("track")); sub.setText(m.optString("artist"));
                play.setIcon("pause");
                String u = m.optString("art", "");
                if (!u.equals(artUrl)) { artUrl = u; art.setImageBitmap(null); if (!u.isEmpty() && !"null".equals(u)) images.load(u, 120, 120, art::setImageBitmap); }
                return;
            }
            JSONObject g = f.optJSONObject("gym"), st = f.optJSONObject("steady");
            JSONObject w = g == null ? null : g.optJSONObject("workout");
            title.setText(w != null ? w.optString("name") : "Rest day");
            String stage = g == null ? "rest" : g.optString("stage");
            String today = st != null && st.optJSONObject("today") != null ? st.optJSONObject("today").optString("status") : "";
            String at = g == null ? "" : UI.hhmmTo12(g.optString("gymTime"));
            String s;
            switch (stage) {
                case "done": s = "Done today. Streak kept."; break;
                case "arrived": s = "At the gym. Have a great session."; break;
                case "leave": s = "Time to head to the gym · " + at; break;
                case "late": s = "partial".equals(today) ? "In progress · finish strong" : "Still time for a short session"; break;
                case "upcoming": s = "Gym at " + at + " · leave " + UI.until((g.optInt("minutesUntil") - g.optInt("leadMinutes")) * 60000L); break;
                default: JSONObject nx = g == null ? null : g.optJSONObject("next"); s = nx != null ? "Next: " + nx.optString("name") : "Recover well";
            }
            sub.setText(s);
            int k = g == null ? 0 : g.optInt("streak");
            streak.setText(String.valueOf(k));
        }
    }
}
