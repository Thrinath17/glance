package dev.glance.ui;

import android.content.Context;
import android.graphics.*;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.*;

/** The context cards on the right of the home screen. Each card re-binds in place from the feed. */
public final class Cards {
    private Cards() {}

    public interface Actions {
        void openAgenda(); void openTodos(); void openMusic(); void openSteady(); void openMap(); void tickTodo(String id); void music(String cmd);
    }

    public abstract static class Card extends LinearLayout {
        public final String key;
        protected final Actions act;
        Card(Context c, String key, Actions act) {
            super(c); this.key = key; this.act = act;
            setOrientation(VERTICAL);
            setBackground(new GlassDrawable(Theme.RADIUS_CARD));
            setPadding(28, 24, 28, 26);
        }
        public abstract void bind(JSONObject feed, long now, int accent);
    }

    // ---------------------------------------------------------------- Next event
    public static class EventCard extends Card {
        final TextView label, title, meta;
        public EventCard(Context c, Actions a) {
            super(c, "event", a);
            label = UI.label(c, "Next", Theme.TEXT_2); addView(label);
            title = UI.text(c, Theme.TITLE - 2, Theme.light(), Theme.TEXT); addView(title, UI.lp(-1, -2, 14));
            meta = UI.text(c, Theme.META, Theme.regular(), Theme.TEXT_2); addView(meta, UI.lp(-1, -2, 10));
            Motion.pressable(this, a::openAgenda);
        }
        @Override public void bind(JSONObject f, long now, int accent) {
            JSONObject e = f.optJSONObject("next");
            if (e == null) return;
            long s = UI.parse(e.optString("start")), en = UI.parse(e.optString("end"));
            boolean live = s <= now && now < en;
            label.setText(UI.spaced(live ? "Now · ends " + UI.until(en - now) : "Next · " + UI.until(s - now)));
            label.setTextColor(live || s - now < 15 * 60000 ? accent : Theme.TEXT_2);
            title.setText(e.optString("title"));
            String m = UI.hm(s) + " – " + UI.hma(en);
            if (!e.isNull("meetUrl")) m += "   ·   " + (e.optString("meetUrl").contains("zoom") ? "Zoom" : e.optString("meetUrl").contains("teams") ? "Teams" : "Google Meet");
            else if (!e.isNull("location")) m += "   ·   " + e.optString("location");
            meta.setText(m);
        }
    }

    // ---------------------------------------------------------------- Tomorrow
    public static class TomorrowCard extends Card {
        final TextView title, meta;
        public TomorrowCard(Context c, Actions a) {
            super(c, "tomorrow", a);
            addView(UI.label(c, "Tomorrow", Theme.TEXT_2));
            title = UI.text(c, Theme.BODY + 4, Theme.light(), Theme.TEXT); addView(title, UI.lp(-1, -2, 12));
            meta = UI.text(c, Theme.META, Theme.regular(), Theme.TEXT_2); addView(meta, UI.lp(-1, -2, 8));
            Motion.pressable(this, a::openAgenda);
        }
        @Override public void bind(JSONObject f, long now, int accent) {
            JSONObject e = firstTomorrow(f, now);
            JSONObject g = f.optJSONObject("gym");
            JSONObject nx = g == null ? null : g.optJSONObject("next");
            if (e != null) { title.setText(e.optString("title")); meta.setText("First up at " + UI.hma(UI.parse(e.optString("start")))); }
            else { title.setText("Nothing scheduled"); meta.setText(""); }
            if (nx != null && meta.getText().length() < 40) meta.setText(meta.getText() + (meta.getText().length() > 0 ? "   ·   " : "") + "Workout: " + nx.optString("name"));
        }
        static JSONObject firstTomorrow(JSONObject f, long now) {
            JSONArray ev = f.optJSONArray("events");
            java.util.Calendar c = java.util.Calendar.getInstance(); c.setTimeInMillis(now); c.add(java.util.Calendar.DATE, 1);
            int d = c.get(java.util.Calendar.DAY_OF_YEAR);
            for (int i = 0; ev != null && i < ev.length(); i++) {
                JSONObject e = ev.optJSONObject(i); if (e.optBoolean("allDay")) continue;
                java.util.Calendar x = java.util.Calendar.getInstance(); x.setTimeInMillis(UI.parse(e.optString("start")));
                if (x.get(java.util.Calendar.DAY_OF_YEAR) == d) return e;
            }
            return null;
        }
    }

    // ---------------------------------------------------------------- Gym (compact)
    public static class GymCard extends Card {
        final TextView label, title, meta, streak;
        final IconView flame;
        public GymCard(Context c, Actions a) {
            super(c, "gym", a);
            LinearLayout top = UI.row(c);
            label = UI.label(c, "Today's workout", Theme.TEXT_2);
            top.addView(label, new LayoutParams(0, -2, 1));
            flame = new IconView(c, "flame", 20).color(Theme.WARN);
            top.addView(flame, UI.lp(24, 24));
            streak = UI.text(c, Theme.META, Theme.medium(), Theme.TEXT);
            top.addView(streak, UI.lpl(-2, -2, 6));
            addView(top);
            title = UI.text(c, Theme.TITLE, Theme.light(), Theme.TEXT); addView(title, UI.lp(-1, -2, 14));
            meta = UI.text(c, Theme.META, Theme.regular(), Theme.TEXT_2); addView(meta, UI.lp(-1, -2, 10));
            Motion.pressable(this, a::openSteady);
        }
        @Override public void bind(JSONObject f, long now, int accent) {
            JSONObject g = f.optJSONObject("gym"); if (g == null) return;
            JSONObject w = g.optJSONObject("workout");
            String stage = g.optString("stage");
            int s = g.optInt("streak");
            streak.setText(String.valueOf(s)); flame.setVisibility(s > 0 ? VISIBLE : GONE); streak.setVisibility(s > 0 ? VISIBLE : GONE);
            if ("rest".equals(stage)) {
                label.setText(UI.spaced("Today"));
                title.setText(w != null ? w.optString("name") : "Rest day");
                JSONObject nx = g.optJSONObject("next");
                meta.setText(nx != null ? "Next workout: " + nx.optString("name") : "Recover well");
                return;
            }
            title.setText(w != null ? w.optString("name") : "Workout");
            String at = UI.hhmmTo12(g.optString("gymTime"));
            switch (stage) {
                case "done": label.setText(UI.spaced("Workout done")); label.setTextColor(Theme.GOOD); meta.setText("Streak kept. Nice work."); break;
                case "arrived": label.setText(UI.spaced("At the gym")); label.setTextColor(Theme.GOOD); meta.setText("Have a great session"); break;
                case "leave": label.setText(UI.spaced("Time to go")); label.setTextColor(accent); meta.setText("Gym at " + at + "   ·   leave now"); break;
                case "late": label.setText(UI.spaced("Still time")); label.setTextColor(Theme.WARN); meta.setText("A short session still counts"); break;
                default: label.setText(UI.spaced("Today's workout")); label.setTextColor(Theme.TEXT_2);
                    int mins = g.optInt("minutesUntil") - g.optInt("leadMinutes");
                    meta.setText("Gym at " + at + "   ·   leave " + UI.until(mins * 60000L));
            }
        }
    }

    // ---------------------------------------------------------------- Gym hero (gym phase)
    public static class GymHero extends Card {
        final TextView label, title, meta, sub;
        final Ring ring;
        public GymHero(Context c, Actions a) {
            super(c, "gymhero", a);
            setPadding(32, 30, 32, 30);
            LinearLayout r = UI.row(c);
            LinearLayout left = UI.col(c);
            label = UI.label(c, "Time to go", Theme.TEXT); left.addView(label);
            title = UI.text(c, Theme.DISPLAY - 8, Theme.light(), Theme.TEXT); left.addView(title, UI.lp(-1, -2, 16));
            meta = UI.text(c, Theme.BODY, Theme.regular(), Theme.TEXT_2); left.addView(meta, UI.lp(-1, -2, 12));
            r.addView(left, new LayoutParams(0, -2, 1));
            ring = new Ring(c); r.addView(ring, UI.lpl(132, 132, 16));
            addView(r);
            sub = UI.text(c, Theme.META, Theme.regular(), Theme.TEXT); sub.setSingleLine(false); sub.setMaxLines(2);
            addView(sub, UI.lp(-1, -2, 22));
            Motion.pressable(this, a::openSteady);
        }
        @Override public void bind(JSONObject f, long now, int accent) {
            JSONObject g = f.optJSONObject("gym"); if (g == null) return;
            ((GlassDrawable) getBackground()).setTint(accent);
            JSONObject w = g.optJSONObject("workout");
            title.setText(w != null ? w.optString("name") : "Workout");
            String stage = g.optString("stage");
            int until = g.optInt("minutesUntil"), lead = g.optInt("leadMinutes", 30);
            int leaveIn = until - lead;
            String at = UI.hhmmTo12(g.optString("gymTime"));
            int s = g.optInt("streak");
            if ("late".equals(stage)) { label.setText(UI.spaced("Still time")); meta.setText("Gym was at " + at); ring.set(1f, "Go", "now", Theme.WARN); }
            else if (leaveIn <= 0) { label.setText(UI.spaced("Time to go")); meta.setText("Gym at " + at); ring.set(1f, "Now", "leave", accent); }
            else { label.setText(UI.spaced("Leave " + UI.until(leaveIn * 60000L))); meta.setText("Gym at " + at); ring.set(1f - Math.min(1f, leaveIn / 45f), String.valueOf(leaveIn), "min", accent); }
            sub.setText(s > 1 ? "You're on a " + s + "-day streak. Don't let today break it." : "Show up today and start a new streak.");
        }
    }

    /** Countdown ring with a number in the middle. */
    public static class Ring extends View {
        float frac; String big = "", small = ""; int color = Theme.TEXT;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF r = new RectF();
        public Ring(Context c) { super(c); }
        void set(float f, String b, String s, int col) { frac = f; big = b; small = s; color = col; invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight(), st = 8;
            r.set(st, st, w - st, h - st);
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(st); p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(0x1FFFFFFF); c.drawArc(r, 0, 360, false, p);
            p.setColor(color); c.drawArc(r, -90, Math.max(2f, 360 * frac), false, p);
            p.setStyle(Paint.Style.FILL); p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Theme.light()); p.setTextSize(44); p.setColor(Theme.TEXT);
            c.drawText(big, w / 2, h / 2 + 10, p);
            p.setTypeface(Theme.medium()); p.setTextSize(13); p.setColor(Theme.TEXT_2);
            c.drawText(UI.spaced(small), w / 2, h / 2 + 34, p);
        }
    }

    // ---------------------------------------------------------------- To-dos
    public static class TodoCard extends Card {
        final TextView label, empty;
        final LinearLayout rows;
        final java.util.Set<String> ticking = new java.util.HashSet<>();
        final int max;
        public TodoCard(Context c, Actions a, int max) {
            super(c, "todos", a);
            this.max = max;
            label = UI.label(c, "To-do", Theme.TEXT_2); addView(label);
            rows = UI.col(c); addView(rows, UI.lp(-1, -2, 10));
            empty = UI.text(c, Theme.BODY, Theme.light(), Theme.TEXT_2); empty.setText("All clear"); addView(empty, UI.lp(-2, -2, 12));
            Motion.pressable(this, a::openTodos);
        }
        @Override public void bind(JSONObject f, long now, int accent) {
            JSONArray t = f.optJSONArray("todos");
            int n = t == null ? 0 : t.length();
            label.setText(UI.spaced(n > 0 ? "To-do · " + n : "To-do"));
            rows.removeAllViews();
            empty.setVisibility(n == 0 ? VISIBLE : GONE);
            int shown = 0;
            for (int i = 0; i < n && shown < max; i++) {
                JSONObject x = t.optJSONObject(i);
                if (ticking.contains(x.optString("id"))) continue;
                rows.addView(todoRow(getContext(), x, act, accent, ticking), UI.lp(-1, 56));
                shown++;
            }
        }
    }

    /** One tappable to-do: the circle ticks with a fill + check, then the row slides away. */
    public static View todoRow(final Context c, final JSONObject x, final Actions act, final int accent, final java.util.Set<String> ticking) {
        final LinearLayout r = UI.row(c);
        final Check box = new Check(c, accent);
        r.addView(box, UI.lp(56, 56));
        LinearLayout txt = UI.col(c);
        TextView title = UI.text(c, Theme.BODY, Theme.regular(), Theme.TEXT); title.setText(x.optString("title")); txt.addView(title);
        String m = x.optBoolean("overdue") ? "Overdue" : x.optBoolean("dueToday") ? "Today" : null;
        if (m != null) { TextView mt = UI.text(c, Theme.LABEL + 1, Theme.medium(), x.optBoolean("overdue") ? Theme.WARN : accent); mt.setText(m); txt.addView(mt, UI.lp(-2, -2, 4)); }
        r.addView(txt, UI.lpl(0, -2, 6)); ((LinearLayout.LayoutParams) txt.getLayoutParams()).weight = 1;
        final String id = x.optString("id");
        Motion.pressable(box, () -> {
            if (ticking.contains(id)) return;
            ticking.add(id);
            box.tick();
            r.animate().alpha(0f).translationX(40f).setStartDelay(520).setDuration(Theme.T_BASE).setInterpolator(Theme.EASE).withLayer()
                    .withEndAction(() -> { r.setVisibility(View.GONE); act.tickTodo(id); }).start();
        });
        return r;
    }

    public static class Check extends View {
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); float f = 0; final int accent;
        public Check(Context c, int accent) { super(c); this.accent = accent; }
        void tick() {
            android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0, 1); a.setDuration(Theme.T_BASE); a.setInterpolator(Theme.EASE);
            a.addUpdateListener(v -> { f = (float) v.getAnimatedValue(); invalidate(); }); a.start();
        }
        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = 13;
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1.8f); p.setColor(f > 0 ? accent : Theme.TEXT_3);
            c.drawCircle(cx, cy, r, p);
            if (f > 0) {
                p.setStyle(Paint.Style.FILL); p.setColor(accent); c.drawCircle(cx, cy, r * f, p);
                if (f > .5f) Icons.draw(c, "check", cx - 10, cy - 10, 20, Theme.alpha(0xFF050608, (f - .5f) * 2));
            }
        }
    }

    // ---------------------------------------------------------------- Now playing
    public static class MusicCard extends Card {
        final ImageView art; final TextView title, artist; final IconView play; final Progress bar;
        final dev.glance.data.Images images; String artUrl = "";
        public MusicCard(Context c, Actions a, dev.glance.data.Images images) {
            super(c, "music", a);
            this.images = images;
            setPadding(20, 20, 24, 20);
            LinearLayout r = UI.row(c);
            art = new Rounded(c, Theme.RADIUS_ART - 6); r.addView(art, UI.lp(88, 88));
            LinearLayout t = UI.col(c);
            title = UI.text(c, Theme.BODY + 2, Theme.regular(), Theme.TEXT); t.addView(title);
            artist = UI.text(c, Theme.META, Theme.regular(), Theme.TEXT_2); t.addView(artist, UI.lp(-1, -2, 6));
            bar = new Progress(c); t.addView(bar, UI.lp(-1, 4, 14));
            r.addView(t, new LayoutParams(0, -2, 1)); ((LayoutParams) t.getLayoutParams()).leftMargin = 20;
            play = new IconView(c, "pause", 26).circle(0x1FFFFFFF);
            r.addView(play, UI.lpl(64, 64, 16));
            addView(r);
            Motion.pressable(play, () -> a.music(play.icon().equals("pause") ? "pause" : "play"));
            Motion.pressable(this, a::openMusic);
        }
        @Override public void bind(JSONObject f, long now, int accent) {
            JSONObject m = f.optJSONObject("music"); if (m == null) return;
            title.setText(m.optString("track"));
            artist.setText(m.optString("artist"));
            play.setIcon(m.optBoolean("isPlaying") ? "pause" : "play");
            bar.set(m.optLong("progressMs"), m.optLong("durationMs"), m.optBoolean("isPlaying"), accent);
            String u = m.optString("art", "");
            if (!u.equals(artUrl)) { artUrl = u; Art.load(images, u, m.optString("track"), art, 176); }
        }
    }

    /** Thin progress bar that advances itself between feed updates. */
    public static class Progress extends View {
        long pos, dur, at; boolean playing; int color = Theme.TEXT; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF r = new RectF();
        public Progress(Context c) { super(c); }
        public void setPlaying(boolean p) { pos = now(); at = System.currentTimeMillis(); playing = p; invalidate(); }
        public void set(long pos, long dur, boolean playing, int color) { this.pos = pos; this.dur = dur; this.playing = playing; this.color = color; at = System.currentTimeMillis(); invalidate(); }
        public long now() { return Math.min(dur, pos + (playing ? System.currentTimeMillis() - at : 0)); }
        @Override protected void onDraw(Canvas c) {
            float w = getWidth(), h = getHeight();
            p.setColor(0x24FFFFFF); r.set(0, 0, w, h); c.drawRoundRect(r, h / 2, h / 2, p);
            float f = dur > 0 ? (float) now() / dur : 0;
            p.setColor(Theme.TEXT); r.set(0, 0, Math.max(h, w * f), h); c.drawRoundRect(r, h / 2, h / 2, p);
            if (playing) postInvalidateDelayed(1000);
        }
    }

    /** ImageView with rounded corners (clipPath is software-only on 4.4; a BitmapShader stays on the GPU). */
    public static class Rounded extends ImageView {
        final float rad; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); final RectF r = new RectF(); Bitmap bmp; final Matrix m = new Matrix();
        public Rounded(Context c, float rad) { super(c); this.rad = rad; }
        public boolean hasImage() { return bmp != null; }
        @Override public void setImageBitmap(Bitmap b) { bmp = b; p.setShader(b == null ? null : new BitmapShader(b, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            r.set(0, 0, getWidth(), getHeight());
            if (bmp == null) { p.setShader(null); p.setColor(0x1AFFFFFF); c.drawRoundRect(r, rad, rad, p); return; }
            p.setColor(0xFFFFFFFF);   // reset: the placeholder's 10% alpha must not carry over to the artwork
            float s = Math.max(getWidth() / (float) bmp.getWidth(), getHeight() / (float) bmp.getHeight());
            m.setScale(s, s); m.postTranslate((getWidth() - bmp.getWidth() * s) / 2, (getHeight() - bmp.getHeight() * s) / 2);
            p.getShader().setLocalMatrix(m);
            c.drawRoundRect(r, rad, rad, p);
        }
    }
}
