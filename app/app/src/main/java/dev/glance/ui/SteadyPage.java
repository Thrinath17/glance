package dev.glance.ui;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import org.json.*;

/** steady., in its own dark theme: today's session, streak, this week, adherence and recent sessions (read-only). */
public class SteadyPage extends Page {
    // steady.'s dark tokens (workout-dashboard.css, body[data-theme="dark"])
    static final int BG = 0xFF021861, SURFACE = 0xFF0A286F, SUNKEN = 0xFF0D2F7A, BORDER = 0xFF28417F,
            TEXT = 0xFFF4F6FF, MUTED = 0xFFC1C9E1, ACCENT = 0xFFDE1110, ACCENT_TEXT = 0xFFFF8A84, SUCCESS = 0xFF6FD39B, WARNING = 0xFFF2C14E;
    private final TextView date, todayEyebrow, todayName, todayStatus, streakNum, streakLabel, adhText, recentTitle, emptyMsg;
    private final LinearLayout week, recent, recent2;
    private final TextView mark; private final View dot, todayCard, streakCard;
    private final Bar adh;
    private final View content;

    public SteadyPage(Context c, Actions a) {
        super(c, a, BG);
        FrameLayout root = new FrameLayout(c); content = root; addView(root, new LayoutParams(-1, -1));
        // header: wordmark + date
        mark = UI.text(c, 34, Theme.semibold(), TEXT); mark.setText("steady"); root.addView(mark, UI.at(-2, -2, 64, 48));
        dot = new View(c); dot.setBackground(circle(ACCENT)); root.addView(dot, UI.at(10, 10, 64 + (int) mark.getPaint().measureText("steady") + 4, 76));
        date = UI.text(c, 18, Theme.regular(), MUTED); date.setGravity(Gravity.RIGHT); root.addView(date, UI.at(500, -2, 1280 - 64 - 500, 62));

        // today card
        LinearLayout today = card(c); today.setPadding(32, 28, 32, 28);
        todayEyebrow = UI.label(c, "Today", ACCENT_TEXT); today.addView(todayEyebrow);
        todayName = UI.text(c, 40, Theme.medium(), TEXT); today.addView(todayName, UI.lp(-1, -2, 14));
        todayStatus = UI.text(c, 20, Theme.regular(), MUTED); today.addView(todayStatus, UI.lp(-1, -2, 12));
        root.addView(today, UI.at(1280 - 128 - 400 - 24, 186, 64, 116)); todayCard = today;

        // streak card
        LinearLayout st = card(c); st.setGravity(Gravity.CENTER); st.setPadding(24, 24, 24, 24);
        LinearLayout sr = UI.row(c); sr.setGravity(Gravity.CENTER);
        sr.addView(new IconView(c, "flame", 34).color(ACCENT), UI.lp(40, 40));
        streakNum = UI.text(c, 64, Theme.light(), TEXT); streakNum.setIncludeFontPadding(false); sr.addView(streakNum, UI.lpl(-2, -2, 10));
        st.addView(sr);
        streakLabel = UI.text(c, 18, Theme.regular(), MUTED); streakLabel.setGravity(Gravity.CENTER); st.addView(streakLabel, UI.lp(-2, -2, 4));
        root.addView(st, UI.at(400, 186, 1280 - 64 - 400, 116)); streakCard = st;

        // week strip
        week = UI.row(c); root.addView(week, UI.at(1280 - 128, 150, 64, 330));
        // adherence
        adhText = UI.text(c, 18, Theme.regular(), MUTED); root.addView(adhText, UI.at(800, -2, 64, 504));
        adh = new Bar(c); root.addView(adh, UI.at(1280 - 128, 10, 64, 538));
        // recent sessions
        recentTitle = UI.label(c, "Recent sessions", MUTED); root.addView(recentTitle, UI.at(-2, -2, 64, 580));
        recent = UI.row(c); root.addView(recent, UI.at(1280 - 128, 110, 64, 610));
        recent2 = UI.row(c); root.addView(recent2, UI.at(1280 - 128, 110, 64, 736));

        emptyMsg = UI.text(c, 26, Theme.regular(), MUTED); emptyMsg.setGravity(Gravity.CENTER); emptyMsg.setText("Loading your steady. data…");
        addView(emptyMsg, UI.at(1280, -2, 0, 380));
    }
    @Override protected void layout(int w, int h) {
        int x = 64, cw = w - 128;
        put(dot, 64 + (int) mark.getPaint().measureText("steady") + 4, 76, 10, 10);
        put(date, w - 64 - 500, 62, 500, -2);
        if (w > h) {
            put(todayCard, x, 116, cw - 424, 186); put(streakCard, w - 64 - 400, 116, 400, 186);
            put(week, x, 330, cw, 150); put(adhText, x, 504, 800, -2); put(adh, x, 538, cw, 10);
            put(recentTitle, x, 580, -2, -2); put(recent, x, 610, cw, 110); recent2.setVisibility(GONE);
        } else {
            put(todayCard, x, 120, cw, 186); put(streakCard, x, 330, cw, 176);
            put(week, x, 530, cw, 160); put(adhText, x, 714, cw, -2); put(adh, x, 748, cw, 10);
            put(recentTitle, x, 796, -2, -2); put(recent, x, 828, cw, 120); put(recent2, x, 964, cw, 120); recent2.setVisibility(VISIBLE);
        }
    }
    static GradientDrawable circle(int c) { GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(c); return g; }
    static GradientDrawable box(int fill, int stroke, float r) { GradientDrawable g = new GradientDrawable(); g.setColor(fill); g.setCornerRadius(r); if (stroke != 0) g.setStroke(1, stroke); return g; }
    static LinearLayout card(Context c) { LinearLayout l = UI.col(c); l.setBackground(box(SURFACE, BORDER, 16)); return l; }

    @Override protected String signature(JSONObject f) { return part(f, "steady") + part(f, "date"); }
    @Override protected void bind(JSONObject f) {
        JSONObject s = f.optJSONObject("steady");
        content.setVisibility(s == null ? GONE : VISIBLE); emptyMsg.setVisibility(s == null ? VISIBLE : GONE);
        if (s == null) return;
        date.setText(UI.dateLine(java.util.Calendar.getInstance()));
        JSONObject t = s.optJSONObject("today");
        String day = new java.text.SimpleDateFormat("EEE", java.util.Locale.US).format(new java.util.Date());
        todayEyebrow.setText(UI.spaced("Today · " + day));
        todayName.setText(t.optString("name"));
        String status = t.optString("status");
        boolean rest = !"Training".equals(t.optString("kind"));
        if ("done".equals(status)) { todayStatus.setText("Done. Nice work."); todayStatus.setTextColor(SUCCESS); }
        else if ("partial".equals(status)) { int n = t.optInt("exercises"); todayStatus.setText("In progress · " + n + (n == 1 ? " exercise" : " exercises") + " logged"); todayStatus.setTextColor(WARNING); }
        else if (rest) { todayStatus.setText("Rest and recover"); todayStatus.setTextColor(MUTED); }
        else { todayStatus.setText("Not started yet"); todayStatus.setTextColor(MUTED); }
        int streak = s.optInt("streak");
        streakNum.setText(String.valueOf(streak));
        streakLabel.setText(streak == 1 ? "day streak" : "day streak");
        // week
        week.removeAllViews();
        JSONArray w = s.optJSONArray("week");
        for (int i = 0; w != null && i < w.length(); i++) week.addView(dayCell(w.optJSONObject(i)), weekLp(i));
        JSONObject ad = s.optJSONObject("adherence");
        int done = ad.optInt("completed"), planned = ad.optInt("planned");
        adhText.setText(done + " of " + planned + " planned training days completed so far");
        adh.set(planned == 0 ? 0 : done / (float) planned);
        // recent
        recent.removeAllViews(); recent2.removeAllViews();
        JSONArray r = s.optJSONArray("recent");
        int per = portrait() ? 2 : 4;
        for (int i = 0; r != null && i < Math.min(4, r.length()); i++) {
            LinearLayout row = i < per ? recent : recent2;
            LinearLayout.LayoutParams lp = UI.lpl(0, -1, row.getChildCount() == 0 ? 0 : 16); lp.weight = 1;
            row.addView(recentCell(r.optJSONObject(i)), lp);
        }
    }
    private LinearLayout.LayoutParams weekLp(int i) { LinearLayout.LayoutParams p = UI.lpl(0, -1, i == 0 ? 0 : 12); p.weight = 1; return p; }
    private View dayCell(JSONObject d) {
        Context c = getContext();
        String state = d.optString("state");
        boolean today = "today".equals(state);
        LinearLayout v = UI.col(c); v.setGravity(Gravity.CENTER_HORIZONTAL); v.setPadding(8, 16, 8, 14);
        v.setBackground(box(today ? SUNKEN : SURFACE, today ? ACCENT : BORDER, 14));
        TextView dn = UI.text(c, 15, Theme.medium(), today ? ACCENT_TEXT : MUTED); dn.setText(UI.spaced(d.optString("day"))); v.addView(dn);
        TextView num = UI.text(c, 26, Theme.regular(), TEXT); num.setText(String.valueOf(Integer.parseInt(d.optString("date").substring(8)))); v.addView(num, UI.lp(-2, -2, 6));
        v.addView(new StateMark(c, state), UI.lp(26, 26, 8));
        TextView name = UI.text(c, 13, Theme.regular(), MUTED); name.setGravity(Gravity.CENTER); name.setText("rest".equals(state) ? "Rest" : d.optString("name"));
        v.addView(name, UI.lp(-1, -2, 8));
        return v;
    }
    private View recentCell(JSONObject l) {
        Context c = getContext();
        LinearLayout v = UI.col(c); v.setBackground(box(SURFACE, BORDER, 14)); v.setPadding(20, 16, 20, 16);
        TextView d = UI.text(c, 14, Theme.medium(), MUTED);
        try { java.util.Date dt = new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).parse(l.optString("date")); d.setText(UI.spaced(new java.text.SimpleDateFormat("EEE d MMM", java.util.Locale.US).format(dt))); } catch (Exception e) { d.setText(l.optString("date")); }
        v.addView(d);
        TextView n = UI.text(c, 20, Theme.medium(), TEXT); n.setText(l.optString("type")); v.addView(n, UI.lp(-1, -2, 8));
        boolean done = "complete".equals(l.optString("status"));
        TextView s = UI.text(c, 15, Theme.regular(), done ? SUCCESS : WARNING); s.setText(done ? "Completed" : "Partial"); v.addView(s, UI.lp(-2, -2, 6));
        return v;
    }
    /** done ●  partial ◐  today ○(accent)  planned ○  missed ×  rest – */
    static class StateMark extends View {
        final String s; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        StateMark(Context c, String s) { super(c); this.s = s; }
        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(cx, cy) - 2;
            p.setStrokeWidth(2.2f);
            switch (s) {
                case "done": p.setStyle(Paint.Style.FILL); p.setColor(SUCCESS); c.drawCircle(cx, cy, r, p); Icons.draw(c, "check", cx - r * .8f, cy - r * .8f, r * 1.6f, BG); break;
                case "partial": p.setStyle(Paint.Style.STROKE); p.setColor(WARNING); c.drawCircle(cx, cy, r, p); p.setStyle(Paint.Style.FILL); c.drawArc(new RectF(cx - r, cy - r, cx + r, cy + r), 90, 180, true, p); break;
                case "today": p.setStyle(Paint.Style.STROKE); p.setColor(ACCENT); c.drawCircle(cx, cy, r, p); break;
                case "planned": p.setStyle(Paint.Style.STROKE); p.setColor(BORDER); c.drawCircle(cx, cy, r, p); break;
                case "missed": p.setColor(MUTED); c.drawLine(cx - r * .6f, cy - r * .6f, cx + r * .6f, cy + r * .6f, p); c.drawLine(cx + r * .6f, cy - r * .6f, cx - r * .6f, cy + r * .6f, p); break;
                default: p.setColor(BORDER); c.drawLine(cx - r * .6f, cy, cx + r * .6f, cy, p);
            }
        }
    }
    static class Bar extends View {
        float f; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); final RectF r = new RectF();
        Bar(Context c) { super(c); }
        void set(float x) { f = Math.max(0, Math.min(1, x)); invalidate(); }
        @Override protected void onDraw(Canvas c) {
            float h = getHeight(); p.setColor(SUNKEN); r.set(0, 0, getWidth(), h); c.drawRoundRect(r, h / 2, h / 2, p);
            p.setColor(ACCENT); r.set(0, 0, Math.max(h, getWidth() * f), h); c.drawRoundRect(r, h / 2, h / 2, p);
        }
    }
}
