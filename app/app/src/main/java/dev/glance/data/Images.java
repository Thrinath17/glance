package dev.glance.data;

import android.graphics.*;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.util.LruCache;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;

/** Small image loader: downsampled decode, memory LRU, disk cache, and a cheap "blur" by downscale. */
public class Images {
    public interface Cb { void done(Bitmap b); }
    private final LruCache<String, Bitmap> mem = new LruCache<String, Bitmap>(24 * 1024 * 1024) {
        @Override protected int sizeOf(String k, Bitmap b) { return b.getByteCount(); }
    };
    private final Handler io, ui = new Handler(Looper.getMainLooper());
    private final File dir, newsDir;
    private final Prefs prefs;

    public Images(File cacheDir, Prefs prefs) {
        this.prefs = prefs;
        dir = new File(cacheDir, "img"); dir.mkdirs(); newsDir = new File(cacheDir, "news-img"); newsDir.mkdirs();
        HandlerThread t = new HandlerThread("img", android.os.Process.THREAD_PRIORITY_BACKGROUND); t.start(); io = new Handler(t.getLooper());
    }

    private Handler pre;
    /** Download these to the frame's storage in the background (lowest priority), so they work offline. */
    public void prefetch(final java.util.List<String> urls) {
        if (pre == null) { HandlerThread t = new HandlerThread("prefetch", android.os.Process.THREAD_PRIORITY_LOWEST); t.start(); pre = new Handler(t.getLooper()); }
        pre.removeCallbacksAndMessages(null);
        pre.post(() -> { for (String u : urls) { try { fetch(u); } catch (Exception e) { return; } } });   // stop at the first failure (hub away); retried on the next feed
    }
    /** Download soon-to-be-shown news pictures (kept apart from the favourites; two days, then deleted). */
    public void warm(final java.util.List<String> urls) {
        io.post(() -> {
            File[] old = newsDir.listFiles(); long now = System.currentTimeMillis();
            for (int i = 0; old != null && i < old.length; i++) if (now - old[i].lastModified() > 48 * 3600_000L) old[i].delete();
            for (String u : urls) { try { if (u != null && u.startsWith("/glanceNews/")) fetch(u); } catch (Exception ignored) {} }
        });
    }
    public void load(final String url, final int maxW, final int maxH, final Cb cb) {
        if (url == null || url.isEmpty()) { cb.done(null); return; }
        final String key = url + "@" + maxW + "x" + maxH;
        Bitmap hit = mem.get(key);
        if (hit != null) { cb.done(hit); return; }
        io.post(() -> {
            Bitmap b = null;
            try { b = decode(fetch(url), maxW, maxH); } catch (Exception ignored) {}
            final Bitmap r = b;
            if (r != null) mem.put(key, r);
            ui.post(() -> cb.done(r));
        });
    }

    /** Soft blurred backdrop: tiny downscale, then filtered upscale at draw time. */
    public static Bitmap soft(Bitmap src) {
        if (src == null) return null;
        Bitmap small = Bitmap.createScaledBitmap(src, 24, 24, true);
        return Bitmap.createScaledBitmap(small, 96, 96, true);
    }

    private File fetch(String url) throws IOException {
        boolean news = url.startsWith("/glanceNews/");                    // signed picture addresses from the cloud
        String abs = news ? prefs.feedUrl() + url : url.startsWith("/") ? prefs.hubUrl() + url : url;   // relative = served by the Mac (photos)
        // Hosts this Android can't validate (e.g. Spotify's CDN) go through the cloud's art proxy.
        if (abs.startsWith("https://") && !abs.contains("googleapis.com") && !abs.startsWith(prefs.feedUrl()))
            abs = prefs.feedUrl() + "/glanceArt?u=" + java.net.URLEncoder.encode(url, "UTF-8") + "&key=" + java.net.URLEncoder.encode(prefs.key(), "UTF-8");
        File f = new File(news ? newsDir : dir, Integer.toHexString(abs.hashCode()) + ".img");
        if (f.exists() && f.length() > 0) return f;
        HttpURLConnection c = (HttpURLConnection) new URL(abs).openConnection();
        c.setConnectTimeout(8000); c.setReadTimeout(20000);
        InputStream in = c.getInputStream();
        f.getParentFile().mkdirs();   // the folder may have been cleared while the app runs
        File tmp = new File(f.getParentFile(), f.getName() + ".tmp");
        OutputStream o = new FileOutputStream(tmp); byte[] buf = new byte[16384]; int n;
        while ((n = in.read(buf)) > 0) o.write(buf, 0, n);
        o.close(); in.close(); c.disconnect();
        tmp.renameTo(f);
        return f;
    }
    private static Bitmap decode(File f, int maxW, int maxH) {
        BitmapFactory.Options o = new BitmapFactory.Options(); o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        int s = 1; while (o.outWidth / (s * 2) >= maxW && o.outHeight / (s * 2) >= maxH) s *= 2;
        o = new BitmapFactory.Options(); o.inSampleSize = s; o.inPreferredConfig = Bitmap.Config.ARGB_8888;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }
}
