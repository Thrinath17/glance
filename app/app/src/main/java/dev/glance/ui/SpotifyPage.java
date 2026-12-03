package dev.glance.ui;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import dev.glance.data.Images;
import org.json.*;
import java.util.*;

/**
 * Spotify, like the app: Now Playing (full-colour artwork, real controls) beside your library —
 * Playlists, Liked Songs, Albums, Podcasts, Recently played. Tap an item to see its songs or episodes;
 * tap a song to play it in context. Everything comes from your Spotify account through the hub.
 */
public class SpotifyPage extends Page {
    static final int GREEN = 0xFF1ED760, BG = 0xFF121212, CARD = 0xFF1F1F1F, CHIP = 0xFF2A2A2A, MUTED = 0xFFB3B3B3;
    static final String[][] TABS = {{"playlists", "Playlists"}, {"liked", "Liked Songs"}, {"albums", "Albums"}, {"podcasts", "Podcasts"}, {"recent", "Recently played"}};
    private final Images images;
    // now playing
    private final Cards.Rounded art; private final TextView label, track, artist, pos, dur; private final Cards.Progress bar;
    private final IconView play, shuffle, prev, next;
    // library
    private final LinearLayout tabs; private final ScrollView scroll; private final LinearLayout list; private final TextView empty;
    private String tab = "playlists", artUrl = "";
    private JSONObject detail;              // open item (playlist/album/show) or null
    private final Map<String, JSONArray> cache = new HashMap<>();
    private final Map<String, Long> cachedAt = new HashMap<>();
    private boolean connected;
    private final Runnable clock = new Runnable() { public void run() { pos.setText(fmt(bar.now())); postDelayed(this, 1000); } };

    public SpotifyPage(Context c, Actions a, Images images) {
        super(c, a, BG);
        this.images = images;
        art = new Cards.Rounded(c, 10); addView(art);
        label = UI.label(c, "Now playing", MUTED); addView(label);
        track = UI.text(c, 30, Theme.semibold(), Theme.TEXT); addView(track);
        artist = UI.text(c, 20, Theme.regular(), MUTED); addView(artist);
        bar = new Cards.Progress(c); addView(bar);
        pos = UI.text(c, 14, Theme.regular(), MUTED); addView(pos);
        dur = UI.text(c, 14, Theme.regular(), MUTED); dur.setGravity(Gravity.RIGHT); addView(dur);
        shuffle = new IconView(c, "shuffle", 24).color(MUTED); addView(shuffle);
        prev = new IconView(c, "prev", 30); addView(prev);
        play = new IconView(c, "play", 32).circle(Theme.TEXT).color(0xFF000000); addView(play);
        next = new IconView(c, "next", 30); addView(next);
        Motion.pressable(prev, () -> send("previous"));
        Motion.pressable(next, () -> send("next"));
        Motion.pressable(play, () -> { boolean p = play.icon().equals("pause"); play.setIcon(p ? "play" : "pause"); bar.setPlaying(!p); send(p ? "pause" : "play"); });
        Motion.pressable(shuffle, () -> { boolean on = shuffle.tag != 1; shuffle.tag = on ? 1 : 0; shuffle.color(on ? GREEN : MUTED); sendV("shuffle", on ? 1 : 0); });

        tabs = UI.row(c); addView(tabs);
        for (final String[] t : TABS) {
            TextView chip = UI.text(c, 16, Theme.medium(), Theme.TEXT); chip.setText(t[1]); chip.setGravity(Gravity.CENTER); chip.setPadding(20, 0, 20, 0);
            chip.setTag(t[0]); tabs.addView(chip, UI.lpl(-2, 44, tabs.getChildCount() == 0 ? 0 : 10));
            Motion.pressable(chip, () -> { tab = t[0]; detail = null; styleTabs(); load(); });
        }
        styleTabs();
        scroll = new ScrollView(c); scroll.setVerticalScrollBarEnabled(false); scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        list = UI.col(c); scroll.addView(list, new ScrollView.LayoutParams(-1, -2));
        addView(scroll);
        empty = UI.text(c, 20, Theme.regular(), MUTED); empty.setGravity(Gravity.CENTER); empty.setSingleLine(false); empty.setMaxLines(3); addView(empty);
    }
    private void styleTabs() {
        for (int i = 0; i < tabs.getChildCount(); i++) {
            TextView t = (TextView) tabs.getChildAt(i); boolean on = tab.equals(t.getTag());
            GradientDrawable g = new GradientDrawable(); g.setCornerRadius(22); g.setColor(on ? GREEN : CHIP); t.setBackground(g);
            t.setTextColor(on ? 0xFF000000 : Theme.TEXT);
        }
    }

    private int listW, cols;
    @Override protected void layout(int w, int h) {
        if (w > h) {
            int lx = 56, aw = 330;
            put(art, lx, 56, aw, aw); put(label, lx, 408, aw, -2); put(track, lx, 436, aw, -2); put(artist, lx, 478, aw, -2);
            put(bar, lx, 528, aw, 5); put(pos, lx, 542, 100, -2); put(dur, lx + aw - 100, 542, 100, -2);
            put(shuffle, lx - 10, 588, 64, 64); put(prev, lx + 74, 584, 72, 72); put(play, lx + 133, 576, 88, 88); put(next, lx + 208, 584, 72, 72);
            int rx = 440; listW = w - rx - 48; cols = 4;
            put(tabs, rx, 48, listW, 44); put(scroll, rx, 112, listW, h - 112 - 64); put(empty, rx, 320, listW, -2);
        } else {
            int x = 48, aw = 280;
            put(art, x, 64, aw, aw); int tx = x + aw + 28, tw = w - tx - 48;
            put(label, tx, 80, tw, -2); put(track, tx, 108, tw, -2); put(artist, tx, 150, tw, -2);
            put(bar, tx, 210, tw, 5); put(pos, tx, 224, 100, -2); put(dur, tx + tw - 100, 224, 100, -2);
            put(shuffle, tx - 10, 266, 64, 64); put(prev, tx + 60, 262, 72, 72); put(play, tx + 120, 254, 88, 88); put(next, tx + 196, 262, 72, 72);
            listW = w - 96; cols = 3;
            put(tabs, x, 384, listW, 44); put(scroll, x, 448, listW, h - 448 - 70); put(empty, x, 640, listW, -2);
        }
        render();
    }

    private void send(String type) { try { act.command(new JSONObject().put("type", "spotify").put("cmd", new JSONObject().put("type", type))); } catch (JSONException ignored) {} }
    private void sendV(String type, int v) { try { act.command(new JSONObject().put("type", "spotify").put("cmd", new JSONObject().put("type", type).put("value", v))); } catch (JSONException ignored) {} }
    private void playCmd(JSONObject cmd) { try { act.command(new JSONObject().put("type", "spotify").put("cmd", cmd)); } catch (JSONException ignored) {} }
    static String fmt(long ms) { long s = Math.max(0, ms) / 1000; return (s / 60) + ":" + String.format(Locale.US, "%02d", s % 60); }

    // ------------------------------------------------------------------ now playing (from the feed)
    @Override protected String signature(JSONObject f) {
        JSONObject m = f.optJSONObject("music"); if (m == null) return "";
        return m.optString("notice") + "|" + m.optBoolean("connected") + "|" + m.optString("track") + "|" + m.optBoolean("isPlaying") + "|" + m.optBoolean("shuffle") + "|" + (m.optLong("progressMs") / 15000);
    }
    @Override protected void bind(JSONObject f) {
        JSONObject m = f.optJSONObject("music");
        boolean was = connected;
        connected = m != null && m.optBoolean("connected");
        boolean playing = connected && m.optString("track", "").length() > 0 && !m.isNull("track");
        JSONObject d = connected ? m.optJSONObject("device") : null;
        label.setTextColor(MUTED);
        label.setText(UI.spaced(!connected ? "Spotify" : playing ? (d != null ? "Playing on " + d.optString("name") : "Now playing") : "Nothing playing"));
        String notice = connected ? m.optString("notice", "") : "";
        if (!notice.isEmpty() && !"null".equals(notice)) { label.setText(notice); label.setTextColor(0xFFFFB340); }
        track.setText(!connected ? "Not connected" : playing ? m.optString("track") : "Pick something to play");
        artist.setText(!connected ? "Sign in once on your Mac" : playing ? m.optString("artist") : "Keep Spotify open on your iPhone");
        play.setIcon(connected && m.optBoolean("isPlaying") ? "pause" : "play");
        boolean sh = connected && m.optBoolean("shuffle"); shuffle.tag = sh ? 1 : 0; shuffle.color(sh ? GREEN : MUTED);
        bar.set(connected ? m.optLong("progressMs") : 0, connected ? m.optLong("durationMs") : 0, connected && m.optBoolean("isPlaying"), Theme.TEXT);
        pos.setText(fmt(bar.now())); dur.setText(playing ? fmt(m.optLong("durationMs")) : "");
        String u = playing ? m.optString("artLarge", m.optString("art", "")) : "";
        if (!u.equals(artUrl)) { artUrl = u; art.setImageBitmap(null); if (!u.isEmpty() && !"null".equals(u)) images.load(u, 330, 330, b -> { if (u.equals(artUrl)) art.setImageBitmap(b); }); }
        if (connected && !was) load();
    }

    // ------------------------------------------------------------------ library
    private void load() {
        if (!connected) { render(); return; }
        final String key = detail != null ? "d:" + detail.optString("uri") : "t:" + tab;
        Long at = cachedAt.get(key);
        if (at != null && System.currentTimeMillis() - at < 120_000) { render(); return; }
        if (!cache.containsKey(key)) render();   // shows "Loading…"
        String path = detail != null ? "/spotify/tracks?uri=" + enc(detail.optString("uri")) : "/spotify/library?kind=" + tab;
        act.fetch(path, j -> {
            if (j == null) { if (!cache.containsKey(key)) { list.removeAllViews(); empty.setText("Couldn't reach Spotify"); empty.setVisibility(VISIBLE); } return; }
            JSONArray items = j.optJSONArray(detail != null && key.startsWith("d:") ? "tracks" : "items");
            cache.put(key, items == null ? new JSONArray() : items); cachedAt.put(key, System.currentTimeMillis());
            if (j.has("error") && !j.isNull("error")) cache.put(key + ":err", new JSONArray().put(j.optString("error")));
            String now = detail != null ? "d:" + detail.optString("uri") : "t:" + tab;
            if (now.equals(key)) render();
        });
    }
    private static String enc(String s) { try { return java.net.URLEncoder.encode(s, "UTF-8"); } catch (Exception e) { return s; } }

    private void render() {
        if (listW == 0) return;
        list.removeAllViews(); scroll.scrollTo(0, 0);
        if (!connected) { empty.setText("Connect Spotify on your Mac:\n127.0.0.1:8787/spotify/login"); empty.setVisibility(VISIBLE); return; }
        String key = detail != null ? "d:" + detail.optString("uri") : "t:" + tab;
        JSONArray items = cache.get(key);
        if (items == null) { empty.setText("Loading…"); empty.setVisibility(VISIBLE); return; }
        empty.setVisibility(GONE);
        boolean songs = detail != null || "liked".equals(tab) || "recent".equals(tab);
        if (detail != null) list.addView(detailHeader(), UI.lp(-1, -2));
        JSONArray err = cache.get(key + ":err");
        if (items.length() == 0) {
            TextView t = UI.text(getContext(), 18, Theme.regular(), MUTED); t.setSingleLine(false);
            t.setText(err != null ? err.optString(0) : "Nothing here yet"); list.addView(t, UI.lp(-1, -2, 24)); return;
        }
        if (songs) {
            for (int i = 0; i < items.length(); i++) list.addView(songRow(items, i), UI.lp(-1, 72, i == 0 ? 8 : 4));
        } else {
            int gap = 18, tw = (listW - gap * (cols - 1)) / cols;
            LinearLayout row = null;
            for (int i = 0; i < items.length(); i++) {
                if (i % cols == 0) { row = UI.row(getContext()); row.setGravity(Gravity.TOP); list.addView(row, UI.lp(-1, -2, i == 0 ? 0 : 22)); }
                row.addView(tile(items.optJSONObject(i), tw), UI.lpl(tw, -2, i % cols == 0 ? 0 : gap));
            }
        }
        list.addView(new View(getContext()), UI.lp(-1, 24));
    }
    private View detailHeader() {
        Context c = getContext();
        LinearLayout h = UI.row(c); h.setGravity(Gravity.CENTER_VERTICAL);
        IconView back = new IconView(c, "back", 24).circle(CHIP); h.addView(back, UI.lp(52, 52));
        Motion.pressable(back, () -> { detail = null; render(); });
        TextView t = UI.text(c, 26, Theme.semibold(), Theme.TEXT); t.setText(detail.optString("name"));
        LinearLayout.LayoutParams tl = UI.lpl(0, -2, 16); tl.weight = 1; h.addView(t, tl);
        if (!"liked".equals(detail.optString("uri"))) {
            IconView p = new IconView(c, "play", 26).circle(GREEN).color(0xFF000000); h.addView(p, UI.lpl(60, 60, 12));
            Motion.pressable(p, () -> { try { playCmd(new JSONObject().put("type", "playlist").put("uri", detail.optString("uri"))); } catch (JSONException ignored) {} });
        }
        return h;
    }
    private View tile(final JSONObject it, int tw) {
        Context c = getContext();
        LinearLayout v = UI.col(c);
        final Cards.Rounded im = new Cards.Rounded(c, "show".equals(it.optString("type")) ? 14 : 8);
        v.addView(im, UI.lp(tw, tw));
        String u = it.optString("image", "");
        if ("liked".equals(it.optString("type"))) im.setImageBitmap(likedArt(tw));
        else if (!u.isEmpty() && !"null".equals(u)) images.load(u, tw, tw, im::setImageBitmap);
        TextView n = UI.text(c, 16, Theme.semibold(), Theme.TEXT); n.setText(it.optString("name")); v.addView(n, UI.lp(-1, -2, 10));
        TextView s = UI.text(c, 14, Theme.regular(), MUTED); s.setText(it.optString("sub")); v.addView(s, UI.lp(-1, -2, 4));
        Motion.pressable(v, () -> { detail = it; render(); load(); });
        return v;
    }
    private View songRow(final JSONArray all, final int i) {
        Context c = getContext();
        final JSONObject t = all.optJSONObject(i);
        LinearLayout r = UI.row(c); r.setGravity(Gravity.CENTER_VERTICAL);
        final Cards.Rounded im = new Cards.Rounded(c, 4); r.addView(im, UI.lp(56, 56));
        String u = t.optString("image", ""); if (!u.isEmpty() && !"null".equals(u)) images.load(u, 56, 56, im::setImageBitmap);
        LinearLayout tx = UI.col(c);
        boolean now = t.optString("name").equals(track.getText().toString());
        TextView n = UI.text(c, 18, Theme.medium(), now ? GREEN : Theme.TEXT); n.setText(t.optString("name")); tx.addView(n);
        TextView s = UI.text(c, 14, Theme.regular(), MUTED); s.setText(t.optString("sub")); tx.addView(s, UI.lp(-1, -2, 4));
        LinearLayout.LayoutParams lp = UI.lpl(0, -2, 16); lp.weight = 1; r.addView(tx, lp);
        long d = t.optLong("duration"); if (d > 0) { TextView du = UI.text(c, 14, Theme.regular(), MUTED); du.setText(fmt(d)); r.addView(du, UI.lpl(-2, -2, 12)); }
        Motion.pressable(r, () -> {
            try {
                JSONObject cmd = new JSONObject().put("type", "context").put("offset", t.optString("uri"));
                if (detail != null && !"liked".equals(detail.optString("uri"))) cmd.put("uri", detail.optString("uri"));
                else { JSONArray uris = new JSONArray(); for (int k = 0; k < all.length(); k++) uris.put(all.optJSONObject(k).optString("uri")); cmd.put("uri", "liked").put("uris", uris); }
                playCmd(cmd);
                track.setText(t.optString("name")); artist.setText(t.optString("sub"));
            } catch (JSONException ignored) {}
        });
        return r;
    }
    /** Liked Songs cover: Spotify's purple-to-blue gradient with a white heart. */
    private static android.graphics.Bitmap likedArt(int px) {
        android.graphics.Bitmap b = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888);
        android.graphics.Canvas c = new android.graphics.Canvas(b);
        android.graphics.Paint p = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        p.setShader(new android.graphics.LinearGradient(0, 0, px, px, 0xFF450AF5, 0xFF8E8EE5, android.graphics.Shader.TileMode.CLAMP)); c.drawRect(0, 0, px, px, p);
        Icons.draw(c, "heart", px * .32f, px * .32f, px * .36f, 0xFFFFFFFF);
        return b;
    }
    @Override public void onShown() { removeCallbacks(clock); post(clock); if (connected) load(); }
    @Override public void onHidden() { removeCallbacks(clock); }
}
