package dev.glance.data;

import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * Two sources, merged into one feed:
 *   cloud (always on): weather, steady., gym, Spotify — the base of every feed
 *   Mac hub (when awake): Apple data — Reminders, iCloud Calendar, Photos — laid over the base
 * Both last copies are kept on the frame, so a restart shows everything even with the Mac asleep.
 * Commands go where they belong: Reminders to the Mac (queued while it sleeps), the rest to the cloud.
 */
public class FeedClient {
    public interface Listener { void onFeed(JSONObject feed); void onOffline(boolean offline); }
    static final String[] APPLE = {"todos", "todosSyncedAt", "events", "next", "photos"};

    private final Prefs prefs;
    private final Listener l;
    private final Handler io, ui = new Handler(Looper.getMainLooper());
    private long interval = 30_000;
    private int cloudFails = 0, hubFails = 0;
    private boolean running;
    private JSONObject cloud, hub;
    private long hubAt;
    private String lastMerged = "";
    private File dir;
    private final List<JSONObject> hubQueue = new ArrayList<>();   // reminder changes made while the Mac sleeps

    public FeedClient(Prefs prefs, Listener l) {
        this.prefs = prefs; this.l = l;
        HandlerThread t = new HandlerThread("feed", android.os.Process.THREAD_PRIORITY_BACKGROUND); t.start(); io = new Handler(t.getLooper());
    }
    public void setInterval(long ms) { interval = ms; }
    public void setSaveFile(File f) { dir = f.getParentFile(); }
    private File file(String n) { return new File(dir, n); }

    public void start() {
        if (running) return; running = true;
        io.post(() -> {
            if (cloud == null) cloud = load("feed-cloud.json");
            if (hub == null) { hub = load("feed-hub.json"); File f = file("feed-hub.json"); hubAt = f.exists() ? f.lastModified() : 0; }
            if (cloud == null && hub == null) hub = load("feed.json");   // older single-source copy (came from the Mac)
            JSONArray q = loadArray("hub-queue.json");
            for (int i = 0; q != null && i < q.length(); i++) hubQueue.add(q.optJSONObject(i));
            publish();
            pollCloud.run(); pollHub.run();
        });
    }
    public void stop() { running = false; io.removeCallbacks(pollCloud); io.removeCallbacks(pollHub); }
    public void refreshSoon(long ms) { io.removeCallbacks(pollCloud); io.postDelayed(pollCloud, ms); }

    private final Runnable pollCloud = new Runnable() { public void run() {
        try {
            cloud = new JSONObject(http(prefs.feedUrl(), prefs.key(), "GET", "/glanceFeed", null));
            cloudFails = 0; save("feed-cloud.json", cloud.toString());
            publish();
            ui.post(() -> l.onOffline(false));
        } catch (Exception e) {
            cloudFails++;
            if (cloudFails >= 3) ui.post(() -> l.onOffline(true));
        }
        if (running) io.postDelayed(this, cloudFails > 0 ? Math.min(60_000, 5_000L * cloudFails) : interval);
    } };

    private final Runnable pollHub = new Runnable() { public void run() {
        try {
            flushQueue();
            hub = new JSONObject(http(prefs.hubUrl(), prefs.hubKey(), "GET", "/glanceFeed", null));
            hubFails = 0; hubAt = System.currentTimeMillis(); save("feed-hub.json", hub.toString());
            publish();
        } catch (Exception e) { hubFails++; if (hubFails == 1) publish(); }
        if (running) io.postDelayed(this, hubFails > 0 ? 60_000 : 20_000);   // Mac asleep: check once a minute
    } };

    /** Cloud feed + Apple data from the Mac. */
    private void publish() {
        try {
            JSONObject m = cloud != null ? new JSONObject(cloud.toString()) : hub != null ? new JSONObject(hub.toString()) : null;
            if (m == null) return;
            // Apple data: the newest copy wins — the Mac's (live when awake) or the iPhone's (sent by Shortcuts to the cloud).
            if (hub != null && cloud != null) {
                long phoneTodos = iso(cloud.optString("todosSyncedAt")), phoneEvents = iso(cloud.optString("eventsSyncedAt"));
                if (hubAt >= phoneTodos) for (String k : new String[]{"todos", "todosSyncedAt"}) if (hub.has(k)) m.put(k, hub.get(k));
                if (hubAt >= phoneEvents) for (String k : new String[]{"events", "next"}) if (hub.has(k)) m.put(k, hub.get(k));
                if (hub.has("photos")) m.put("photos", hub.get("photos"));
            }
            m.put("macAwake", hubFails == 0 && hub != null);
            m.put("appleAsOf", hubAt);
            JSONObject src = m.optJSONObject("sources"); if (src == null) { src = new JSONObject(); m.put("sources", src); }
            JSONObject hs = hub == null ? null : hub.optJSONObject("sources");
            src.put("reminders", hs != null && hs.optBoolean("reminders"));
            src.put("calendar", hs != null && hs.optBoolean("calendar"));
            String s = m.toString();
            if (s.equals(lastMerged)) return;
            lastMerged = s;
            final JSONObject f = m;
            ui.post(() -> l.onFeed(f));
        } catch (Exception ignored) {}
    }

    public interface Result { void done(JSONObject j); }
    /** GET a path: Spotify library from the cloud, anything else from the Mac. Result (or null) on the main thread. */
    public void get(final String path, final Result r) {
        io.post(() -> {
            JSONObject j = null;
            try {
                j = path.startsWith("/spotify/")
                        ? new JSONObject(http(prefs.feedUrl(), prefs.key(), "GET", "/glanceSpotify/" + path.substring(9), null))
                        : new JSONObject(http(prefs.hubUrl(), prefs.hubKey(), "GET", path, null));
            } catch (Exception ignored) {}
            final JSONObject f = j; ui.post(() -> r.done(f));
        });
    }
    /** The morning news (its own thread: a new edition can take several seconds to put together). The last good
     *  copy stays on the frame. Result (or null) on the main thread. */
    public void news(final Result r) {
        new Thread(() -> {
            JSONObject j = null;
            try { String s = http(prefs.feedUrl(), prefs.key(), "GET", "/glanceNews", null, 50_000); j = new JSONObject(s); if (j.optJSONArray("sections") == null) j = null; else save("news.json", s); } catch (Exception ignored) {}
            final JSONObject f = j; ui.post(() -> r.done(f));
        }, "news").start();
    }
    public JSONObject savedNews() { return load("news.json"); }
    /** Fire-and-forget. Reminder changes go to the Mac (queued if it's asleep); everything else to the cloud. */
    public void command(final JSONObject cmd) {
        io.post(() -> {
            if (cmd.optString("type").startsWith("todo")) { hubQueue.add(cmd); saveQueue(); flushQueue(); io.removeCallbacks(pollHub); io.postDelayed(pollHub, 1200); }
            else { try { http(prefs.feedUrl(), prefs.key(), "POST", "/glanceCommand", cmd.toString()); } catch (Exception ignored) {} io.removeCallbacks(pollCloud); io.postDelayed(pollCloud, 700); }
        });
    }
    /** Reminder changes: to the Mac when it's awake; otherwise to the cloud, where the iPhone Shortcut applies them.
     *  Never both, so nothing is applied twice. Kept on the frame if neither is reachable. */
    private void flushQueue() {
        while (!hubQueue.isEmpty()) {
            String body = hubQueue.get(0).toString();
            try { http(prefs.hubUrl(), prefs.hubKey(), "POST", "/glanceCommand", body); }
            catch (IOException e) {
                if (e.getMessage() != null && e.getMessage().startsWith("HTTP 4")) { hubQueue.remove(0); saveQueue(); continue; }   // rejected: drop it
                try { http(prefs.feedUrl(), prefs.key(), "POST", "/glanceCommand", body); }                                       // Mac asleep → iPhone
                catch (IOException e2) { return; }                                                                               // offline: keep
            }
            hubQueue.remove(0); saveQueue();
        }
    }
    private static long iso(String s) {
        if (s == null || s.isEmpty() || "null".equals(s)) return 0;
        try { java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", java.util.Locale.US); f.setTimeZone(java.util.TimeZone.getTimeZone("UTC")); return f.parse(s.substring(0, 19)).getTime(); }
        catch (Exception e) { return 0; }
    }
    private void saveQueue() { JSONArray a = new JSONArray(); for (JSONObject o : hubQueue) a.put(o); save("hub-queue.json", a.toString()); }

    // ---------------------------------------------------------------- storage + http
    private void save(String name, String body) {
        if (dir == null) return;
        try { File tmp = file(name + ".tmp"); FileOutputStream o = new FileOutputStream(tmp); o.write(body.getBytes("UTF-8")); o.close(); tmp.renameTo(file(name)); } catch (Exception ignored) {}
    }
    private String readFile(String name) throws IOException {
        File f = file(name); byte[] d = new byte[(int) f.length()];
        DataInputStream in = new DataInputStream(new FileInputStream(f)); in.readFully(d); in.close();
        return new String(d, "UTF-8");
    }
    private JSONObject load(String name) { try { return dir != null && file(name).exists() ? new JSONObject(readFile(name)) : null; } catch (Exception e) { return null; } }
    private JSONArray loadArray(String name) { try { return dir != null && file(name).exists() ? new JSONArray(readFile(name)) : null; } catch (Exception e) { return null; } }

    String http(String base, String key, String method, String path, String body) throws IOException { return http(base, key, method, path, body, 12_000); }
    private String http(String base, String key, String method, String path, String body, int readMs) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(base + path).openConnection();
        c.setConnectTimeout(6000); c.setReadTimeout(readMs);
        c.setRequestMethod(method);
        c.setRequestProperty("x-glance-key", key);
        c.setRequestProperty("accept", "application/json");
        if (body != null) {
            c.setDoOutput(true); c.setRequestProperty("content-type", "application/json");
            OutputStream o = c.getOutputStream(); o.write(body.getBytes("UTF-8")); o.close();
        }
        int code = c.getResponseCode();
        InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
        String s = read(in);
        c.disconnect();
        if (code >= 400) throw new IOException("HTTP " + code);
        return s;
    }
    static String read(InputStream in) throws IOException {
        if (in == null) return "";
        ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close(); return b.toString("UTF-8");
    }
}
