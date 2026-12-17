package dev.glance.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.SystemClock;
import android.text.Layout;
import android.text.StaticLayout;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import dev.glance.data.Images;
import org.json.*;
import java.util.*;

/**
 * The morning paper: five tabs (Local, Tech, Global politics, Sports, Entertainment), one lead story with a
 * picture and four more beside it. The tabs turn by themselves every 3 minutes until paused; a tap on a story
 * opens the full article in a reader. Every control sits along the bottom, the main ones in the two corners,
 * where the thumbs are when the frame is held. Everything comes from the cloud in one piece (text included), so
 * articles open at once and the last edition stays readable offline.
 */
public class NewsPage extends Page {
    static final int PAPER = 0xFF0F0E0C, INK = 0xFFF2EDE3, INK_2 = 0xB8F2EDE3, INK_3 = 0x80F2EDE3, RULE = 0x33F2EDE3, ACCENT = 0xFFE9B872, CHIP = 0x1AF2EDE3;
    static final int TOP = 128, TABS = 60, BAR = 72;   // masthead; tab row; the bottom row shared with the page icons
    static final long TURN = 3 * 60_000;
    private static final Typeface SERIF = Typeface.create("serif", Typeface.NORMAL), SERIF_B = Typeface.create("serif", Typeface.BOLD), SERIF_I = Typeface.create("serif", Typeface.ITALIC);
    private final Images images;
    private final TextView name, clock, date, empty; private final View rule1, rule2, rule3, line;
    private final TextView[] tabs = new TextView[5];
    private final LinearLayout pause; private final IconView pauseIcon, prevTab, nextTab; private final TextView pauseText;
    private final FrameLayout front, reader;
    private ScrollView scroll;
    private JSONObject news; private JSONArray sections = new JSONArray();
    private int tab = 0, W = 1280, H = 800;
    private boolean paused, shown, loading, failed, drawn;
    private long left = TURN, lastTick, askedAt;
    private String open;                    // id of the open article, or null
    private int tabW;
    private final Set<String> noPicture = new HashSet<>();   // pictures that failed to load in this edition

    public NewsPage(Context c, Actions a, Images images) {
        super(c, a, PAPER);
        this.images = images;
        name = UI.text(c, 42, SERIF_B, INK); name.setText("The Daily Glance"); addView(name);
        clock = UI.text(c, 34, Theme.light(), INK); clock.setGravity(Gravity.RIGHT); addView(clock);
        date = UI.text(c, 16, Theme.regular(), INK_2); addView(date);
        rule1 = rule(c, INK_2); rule2 = rule(c, RULE); rule3 = rule(c, RULE);
        for (int i = 0; i < tabs.length; i++) {
            final int k = i;
            tabs[i] = UI.text(c, 19, Theme.semibold(), INK_2); tabs[i].setGravity(Gravity.CENTER); tabs[i].setText(new String[]{"Local", "Tech", "Global politics", "Sports", "Entertainment"}[i]); addView(tabs[i]);
            Motion.pressable(tabs[i], () -> select(k));
        }
        line = new View(c); line.setBackgroundColor(ACCENT); line.setPivotX(0); addView(line);
        pause = UI.row(c); pause.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(); g.setCornerRadius(24); g.setColor(CHIP); pause.setBackground(new android.graphics.drawable.InsetDrawable(g, 0, 8, 0, 8));
        pauseIcon = new IconView(c, "pause", 20).color(INK); pause.addView(pauseIcon, UI.lp(24, 24));
        pauseText = UI.text(c, 16, Theme.medium(), INK); pause.addView(pauseText, UI.lpl(-2, -2, 8)); addView(pause);
        Motion.pressable(pause, () -> setPaused(!paused));
        prevTab = new IconView(c, "left", 26).circle(CHIP).color(INK); addView(prevTab); Motion.pressable(prevTab, () -> step(-1));
        nextTab = new IconView(c, "right", 26).circle(CHIP).color(INK); addView(nextTab); Motion.pressable(nextTab, () -> step(1));
        front = new FrameLayout(c); addView(front);
        empty = UI.text(c, 22, SERIF, INK_2); empty.setGravity(Gravity.CENTER); empty.setSingleLine(false); empty.setMaxLines(3); addView(empty);
        reader = new FrameLayout(c); reader.setBackgroundColor(PAPER); reader.setVisibility(GONE); reader.setClickable(true); addView(reader);
        setPaused(false); tick();
    }
    private View rule(Context c, int col) { View v = new View(c); v.setBackgroundColor(col); addView(v); return v; }

    // ------------------------------------------------------------------ the edition
    @Override protected String signature(JSONObject feed) { return ""; }   // not part of the 30-second feed
    @Override protected void bind(JSONObject feed) {}
    public void setNews(JSONObject n) {
        loading = false; failed = n == null;
        if (n != null && n.optJSONArray("sections") != null) {
            boolean same = news != null && n.optJSONArray("sections").toString().equals(sections.toString());
            noPicture.clear(); news = n; sections = n.optJSONArray("sections");
            List<String> leads = new ArrayList<>();
            for (int i = 0; i < sections.length(); i++) { JSONArray s = stories(i); if (s.length() > 0) leads.add(s.optJSONObject(0).optString("image")); }
            images.warm(leads);
            if (same && drawn) return;
        }
        render(false);
    }
    public long age() { return news == null ? Long.MAX_VALUE : System.currentTimeMillis() - UI.parse(news.optString("generatedAt")); }
    public boolean hasNews() { for (int i = 0; i < sections.length(); i++) if (stories(i).length() > 0) return true; return false; }
    public boolean reading() { return open != null; }
    private JSONArray stories(int i) { JSONObject s = sections.optJSONObject(i); JSONArray a = s == null ? null : s.optJSONArray("stories"); return a == null ? new JSONArray() : a; }
    /** Fetch a new edition unless this one is younger than maxAge (asks at most once a minute). */
    public void refresh(long maxAge) {
        long now = SystemClock.elapsedRealtime();
        if (age() < maxAge || loading || (askedAt > 0 && now - askedAt < 60_000)) return;
        askedAt = now; loading = true; if (!hasNews()) render(false);
        act.fetch("/glanceNews", this::setNews);
    }
    /** A new morning: first tab, turning on, nothing open. */
    public void startMorning() { closeArticle(false); setPaused(false); tab = 0; left = TURN; render(false); }

    // ------------------------------------------------------------------ tabs
    private void select(int i) { left = TURN; if (i == tab) { progress(); return; } tab = i; render(true); }
    private void step(int d) { select((tab + d + tabs.length) % tabs.length); }
    private void setPaused(boolean p) {
        paused = p; lastTick = SystemClock.elapsedRealtime();
        pauseIcon.setIcon(p ? "play" : "pause"); pauseText.setText(p ? "Resume" : "Pause"); progress();
    }
    /** The line over the tab fills as its 3 minutes pass (dim while paused). */
    private void progress() { line.setScaleX(Math.max(.02f, 1 - left / (float) TURN)); line.setAlpha(paused ? .4f : 1f); }
    private final Runnable second = new Runnable() { public void run() {
        long now = SystemClock.elapsedRealtime(), dt = Math.min(5000, now - lastTick); lastTick = now;
        if (!paused && open == null && hasNews()) {
            left -= dt;
            if (left <= 0) { left = TURN; int n = tab; do n = (n + 1) % tabs.length; while (n != tab && stories(n).length() == 0); tab = n; android.util.Log.i("Glance", "news: tab " + n); render(true); }
            else progress();
        }
        postDelayed(this, 1000);
    } };
    @Override public void onShown() { shown = true; lastTick = SystemClock.elapsedRealtime(); removeCallbacks(second); post(second); refresh(30 * 60_000); }
    @Override public void onHidden() { if (!shown) return; shown = false; removeCallbacks(second); closeArticle(false); }
    /** Every minute: the clock in the masthead and the "2 h ago" labels' edition line. */
    public void tick() {
        Calendar c = Calendar.getInstance(); clock.setText(UI.clock12(c) + " " + UI.ampm(c));
        String up = news == null ? "" : "  ·  Updated " + UI.hma(UI.parse(news.optString("generatedAt")));
        date.setText(UI.dateLine(c) + up);
    }

    // ------------------------------------------------------------------ front page
    @Override protected void layout(int w, int h) {
        W = w; H = h; int m = w > h ? 56 : 48, in = w - 2 * m;
        put(name, m, 24, in - 200, -2); put(clock, w - m - 200, 32, 200, -2);
        put(date, m, 80, in, -2);
        put(rule1, m, 108, in, 3); put(rule2, m, 113, in, 1);
        int gap = 8, ty = h - BAR - TABS; tabW = in;
        put(rule3, m, ty, in, 1);
        // Tab widths follow their words, spread over the row.
        float sum = 0; float[] t = new float[tabs.length];
        for (int i = 0; i < t.length; i++) { tabs[i].setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, w > h ? 19 : 17); t[i] = tabs[i].getPaint().measureText(tabs[i].getText().toString()); sum += t[i]; }
        float pad = (tabW - sum - gap * (t.length - 1)) / t.length; int x = m;
        for (int i = 0; i < t.length; i++) { int tw = Math.round(t[i] + pad); put(tabs[i], x, ty, tw, TABS); x += tw + gap; }
        // Bottom corners, beside the page icons: previous on the left; pause and next on the right.
        int by = h - BAR + 2, e = 20, pw = 124;
        put(prevTab, e, by, 64, 64); put(nextTab, w - e - 64, by, 64, 64); put(pause, w - e - 64 - 10 - pw, by, pw, 64);
        put(front, m, TOP, in, h - TOP - TABS - BAR - 12); put(empty, m, h / 2 - 40, in, 100); put(reader, 0, 0, w, h);
        render(false);
        if (open != null) { JSONObject s = find(open); if (s != null) showArticle(s, false); }
    }
    private void render(boolean animate) {
        tick();
        for (int i = 0; i < tabs.length; i++) tabs[i].setTextColor(i == tab ? INK : INK_3);
        LayoutParams tl = (LayoutParams) tabs[tab].getLayoutParams(); if (tl != null && tl.width > 0) put(line, tl.leftMargin, H - BAR - TABS, tl.width, 3);
        progress();
        JSONArray s = stories(tab);
        front.removeAllViews(); drawn = s.length() > 0;
        empty.setVisibility(drawn ? GONE : VISIBLE);
        if (!drawn) { empty.setText(hasNews() ? "No stories in this section right now" : failed && !loading ? "Couldn't reach the news.\nIt tries again by itself." : "Getting today's news…"); return; }
        int fw = W - 2 * (W > H ? 56 : 48), fh = H - TOP - TABS - BAR - 12;
        if (W > H) {
            int lw = 560, gap = 40;
            front.addView(lead(s.optJSONObject(0), lw, fh, 268), UI.at(lw, fh, 0, 0));
            View v = new View(getContext()); v.setBackgroundColor(RULE); front.addView(v, UI.at(1, fh, lw + gap / 2, 0));
            side(s, lw + gap, 0, fw - lw - gap, fh);
        } else {
            int lh = 484; front.addView(lead(s.optJSONObject(0), fw, lh, 244), UI.at(fw, lh, 0, 0));
            side(s, 0, lh, fw, fh - lh);
        }
        if (animate) { front.setAlpha(0f); front.setTranslationY(16f); front.animate().alpha(1f).translationY(0f).setDuration(Theme.T_BASE).setInterpolator(Theme.EASE).withLayer().start(); }
        else { front.animate().cancel(); front.setAlpha(1f); front.setTranslationY(0f); }
    }
    private void side(JSONArray s, int x, int y, int w, int h) {
        int n = Math.min(5, s.length()) - 1; if (n <= 0) return;
        int row = h / 4;
        for (int i = 0; i < n; i++) {
            if (i > 0 || y > 0) { View v = new View(getContext()); v.setBackgroundColor(RULE); front.addView(v, UI.at(w, 1, x, y + i * row)); }
            front.addView(brief(s.optJSONObject(i + 1), w, row), UI.at(w, row, x, y + i * row));
        }
    }
    private View lead(final JSONObject s, int w, int h, int ih) {
        Context c = getContext(); LinearLayout v = UI.col(c); int used = 0;
        String u = s.isNull("image") ? "" : s.optString("image"); boolean pic = !u.isEmpty() && !noPicture.contains(u);
        if (pic) {
            final Cards.Rounded im = new Cards.Rounded(c, 6); v.addView(im, UI.lp(w, ih)); used = ih + 14;
            images.load(u, w, ih, b -> { if (b != null) im.setImageBitmap(b); else { noPicture.add(u); if (im.getParent() != null && v.getParent() != null) render(false); } });   // no picture: a bigger headline takes its place
        }
        TextView k = kicker(s); v.addView(k, UI.lp(w, 20, pic ? 14 : 0)); used += 20;
        float ts = pic ? 31 : 44; TextView t = para(s.optString("title"), ts, SERIF_B, INK, .95f);
        int tn = Math.min(pic ? 3 : 6, lines(t, w)); fit(t, w, tn); v.addView(t, UI.lp(w, -2, 6)); used += 6 + height(t, w, tn);
        TextView d = para(s.optString("summary"), pic ? 19 : 24, Theme.regular(), INK_2, 1.22f);
        int room = h - used - 6, dn = lines(d, w); while (dn > 2 && height(d, w, dn) > room) dn--;
        fit(d, w, dn); v.addView(d, UI.lp(w, -2, 6));
        Motion.pressable(v, () -> openArticle(s));
        return v;
    }
    private View brief(final JSONObject s, int w, int h) {
        LinearLayout v = UI.col(getContext()); v.setPadding(0, 8, 0, 0);
        v.addView(kicker(s), UI.lp(w, 18));
        TextView t = para(s.optString("title"), 20, SERIF_B, INK, .92f); int tn = Math.min(2, lines(t, w)); fit(t, w, tn); v.addView(t, UI.lp(w, -2, 2));
        TextView d = para(s.optString("summary"), 16, Theme.regular(), INK_2, 1.08f);
        int room = h - 8 - 18 - 2 - height(t, w, tn) - 3, dn = Math.min(3, lines(d, w)); while (dn > 1 && height(d, w, dn) > room) dn--;
        fit(d, w, dn); v.addView(d, UI.lp(w, -2));
        Motion.pressable(v, () -> openArticle(s));
        return v;
    }
    /** "Cricket · ESPNcricinfo · 2 h ago · also BBC" (the topic only in Sports and Entertainment) */
    private TextView kicker(JSONObject s) {
        StringBuilder b = new StringBuilder(s.isNull("topic") || s.optString("topic").isEmpty() ? "" : s.optString("topic") + "  ·  ").append(s.optString("source"));
        long at = UI.parse(s.isNull("at") ? null : s.optString("at"));
        if (at > 0) b.append("  ·  ").append(ago(at));
        JSONArray al = s.optJSONArray("also");
        if (al != null && al.length() > 0) { b.append("  ·  also "); for (int i = 0; i < al.length(); i++) b.append(i > 0 ? ", " : "").append(al.optString(i)); }
        TextView k = UI.text(getContext(), 14, Theme.medium(), ACCENT); k.setText(b); return k;
    }
    static String ago(long t) {
        long m = Math.max(0, System.currentTimeMillis() - t) / 60000;
        return m < 1 ? "just now" : m < 60 ? m + " min ago" : m < 24 * 60 ? m / 60 + " h ago" : m / 1440 + (m / 1440 == 1 ? " day ago" : " days ago");
    }
    private TextView para(String s, float size, Typeface f, int col, float spacing) {
        TextView t = UI.text(getContext(), size, f, col); t.setSingleLine(false); t.setLineSpacing(0, spacing); t.setText(s);
        if (spacing < 1) t.setPadding(0, 0, 0, 6);   // tight lines would clip the last line's descenders
        return t;
    }
    /** At most n lines, ending in a whole word and "…" (4.4's own multi-line ellipsis can drop words silently). */
    private static void fit(TextView t, int w, int n) {
        t.setEllipsize(null); t.setMaxLines(n);
        StaticLayout l = measure(t, w); if (l.getLineCount() <= n) return;
        String s = t.getText().toString().substring(0, l.getLineEnd(n - 1)).trim();
        while (true) {
            t.setText(s.replaceAll("[\\s,;:.\\-–—]+$", "") + "…");
            int sp = s.lastIndexOf(' '); if (measure(t, w).getLineCount() <= n || sp < 0) return;
            s = s.substring(0, sp);
        }
    }
    private static StaticLayout measure(TextView t, int w) { return new StaticLayout(t.getText(), t.getPaint(), w, Layout.Alignment.ALIGN_NORMAL, t.getLineSpacingMultiplier(), 0, false); }
    private static int lines(TextView t, int w) { return Math.max(1, measure(t, w).getLineCount()); }
    private static int height(TextView t, int w, int n) { StaticLayout l = measure(t, w); return l.getLineBottom(Math.min(n, l.getLineCount()) - 1) + t.getPaddingBottom(); }

    // ------------------------------------------------------------------ reader
    private JSONObject find(String id) { for (int i = 0; i < sections.length(); i++) { JSONArray a = stories(i); for (int k = 0; k < a.length(); k++) if (id.equals(a.optJSONObject(k).optString("id"))) return a.optJSONObject(k); } return null; }
    /** The story after this one in the open tab (round to the first). */
    private JSONObject following(JSONObject s) {
        JSONArray a = stories(tab); if (a.length() < 2) return null;
        for (int i = 0; i < a.length(); i++) if (a.optJSONObject(i).optString("id").equals(s.optString("id"))) return a.optJSONObject((i + 1) % a.length());
        return null;
    }
    private void openArticle(JSONObject s) { android.util.Log.i("Glance", "news: open " + s.optString("id")); open = s.optString("id"); showArticle(s, true); }
    public void closeArticle(boolean animate) {
        if (open == null) return; open = null; lastTick = SystemClock.elapsedRealtime();
        Runnable gone = () -> { if (open == null) { reader.setVisibility(GONE); reader.removeAllViews(); } };
        reader.animate().cancel();
        if (animate) reader.animate().alpha(0f).translationY(24f).setDuration(Theme.T_FAST).setInterpolator(Theme.EASE).withLayer().withEndAction(gone).start(); else gone.run();
    }
    private void showArticle(JSONObject s, boolean animate) {
        Context c = getContext(); reader.removeAllViews();
        int m = W > H ? 56 : 48, w = W > H ? 780 : W - 2 * m, x = (W - w) / 2;
        scroll = new ScrollView(c); scroll.setOverScrollMode(OVER_SCROLL_NEVER); scroll.setVerticalScrollBarEnabled(false);
        LinearLayout v = UI.col(c); v.setPadding(x, 0, x, 48); scroll.addView(v, new ScrollView.LayoutParams(-1, -2));
        v.addView(para(s.optString("title"), 42, SERIF_B, INK, 1f), UI.lp(w, -2, 44));
        String by = s.isNull("byline") ? "" : s.optString("byline"); long at = UI.parse(s.isNull("at") ? null : s.optString("at"));
        TextView b = UI.text(c, 16, Theme.medium(), ACCENT); b.setText(s.optString("source") + (by.isEmpty() || by.equalsIgnoreCase(s.optString("source")) ? "" : "  ·  " + by) + (at > 0 ? "  ·  " + new java.text.SimpleDateFormat("EEE, MMM d, h:mm a", Locale.US).format(new Date(at)) : "")); v.addView(b, UI.lp(w, -2, 14));
        if (!s.isNull("image")) picture(v, s.optString("image"), "", w);
        JSONArray body = s.optJSONArray("body");
        for (int i = 0; body != null && i < body.length(); i++) {
            JSONObject k = body.optJSONObject(i); String t = k.optString("t"), str = k.optString("x");
            if ("img".equals(t)) picture(v, k.optString("src"), str, w);
            else if ("h".equals(t)) v.addView(para(str, 26, SERIF_B, INK, 1.12f), UI.lp(w, -2, 30));
            else if ("q".equals(t)) { TextView q = para(str, 23, SERIF_I, INK, 1.3f); q.setPadding(24, 0, 0, 0); v.addView(q, UI.lp(w, -2, 20)); }
            else if ("li".equals(t)) { TextView q = para("•  " + str, 22, SERIF, INK, 1.3f); q.setPadding(16, 0, 0, 0); v.addView(q, UI.lp(w, -2, 12)); }
            else v.addView(para(str, 22, SERIF, INK, 1.34f), UI.lp(w, -2, 20));
        }
        View r = new View(c); r.setBackgroundColor(RULE); v.addView(r, UI.lp(w, 1, 36));
        String host = s.optString("url").replaceFirst("^https?://(www\\.)?", ""); int sl = host.indexOf('/'); if (sl > 0) host = host.substring(0, sl);
        TextView src = para("Original article: " + host, 16, Theme.regular(), INK_2, 1.2f); v.addView(src, UI.lp(w, -2, 16));
        reader.addView(scroll, UI.at(W, H - BAR - 6, 0, 0));
        // Bottom corners: back to the paper on the left, the next story on the right.
        int by2 = H - BAR + 2;
        LinearLayout back = UI.row(c); back.addView(new IconView(c, "left", 26).circle(CHIP).color(INK), UI.lp(64, 64));
        TextView bt = UI.text(c, 18, Theme.medium(), INK); bt.setText("Back"); back.addView(bt, UI.lpl(-2, -2, 12));
        Motion.pressable(back, () -> closeArticle(true)); reader.addView(back, UI.at(170, 64, 20, by2));
        final JSONObject nx = following(s);
        if (nx != null) {
            LinearLayout next = UI.row(c); next.setGravity(Gravity.CENTER_VERTICAL | Gravity.RIGHT);
            TextView nt = UI.text(c, 18, Theme.medium(), INK); nt.setText("Next story"); next.addView(nt, UI.lp(-2, -2));
            next.addView(new IconView(c, "right", 26).circle(CHIP).color(INK), UI.lpl(64, 64, 12));
            Motion.pressable(next, () -> openArticle(nx)); reader.addView(next, UI.at(190, 64, W - 20 - 190, by2));
        }
        View tr = new View(c); tr.setBackgroundColor(RULE); reader.addView(tr, UI.at(W - 2 * m, 1, m, H - BAR - 5));
        reader.setVisibility(VISIBLE); reader.animate().cancel();
        if (animate) { reader.setAlpha(0f); reader.setTranslationY(40f); reader.animate().alpha(1f).translationY(0f).setDuration(Theme.T_BASE).setInterpolator(Theme.EASE).withLayer().start(); }
        else { reader.setAlpha(1f); reader.setTranslationY(0f); }
    }
    private void picture(LinearLayout v, String u, String cap, int w) {
        if (u.isEmpty()) return;
        final Cards.Rounded im = new Cards.Rounded(getContext(), 6); final LinearLayout.LayoutParams lp = UI.lp(w, Math.round(w * .5625f), 24); v.addView(im, lp);
        final TextView ct = cap.isEmpty() ? null : para(cap, 15, Theme.regular(), INK_3, 1.15f); if (ct != null) v.addView(ct, UI.lp(w, -2, 8));
        images.load(u, w, Math.round(w * .5625f), b -> {
            if (b == null || b.getWidth() > 3.2f * b.getHeight()) { im.setVisibility(GONE); if (ct != null) ct.setVisibility(GONE); return; }
            lp.height = Math.min(w, Math.round(w * b.getHeight() / (float) b.getWidth())); im.setLayoutParams(lp); im.setImageBitmap(b);   // the picture's own shape
        });
    }
}
