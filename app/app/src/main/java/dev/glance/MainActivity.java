package dev.glance;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.*;
import android.widget.FrameLayout;
import dev.glance.data.*;
import dev.glance.sys.*;
import dev.glance.tv.*;
import dev.glance.ui.*;
import org.json.*;
import java.util.*;

/**
 * Glance: the frame's home screen. A pager of full-screen pages (Home, News, Spotify, steady., Photos,
 * Reminders, Calendar, TV) navigated by swiping, with small page icons at the bottom. Idle → back to Home,
 * then the photo slideshow. From 7 to 9 AM the News page takes Home's place as the resting page.
 */
public class MainActivity extends Activity implements FeedClient.Listener, Cards.Actions, Page.Actions, Bedroom.Listener {
    static final int HOME = 0, NEWS = 1, MUSIC = 2, STEADY = 3, PHOTOS = 4, REMINDERS = 5, CALENDAR = 6, TV = 7;
    static final String[] ICONS = {"home", "news", "music", "dumbbell", "photo", "list", "calendar", "tv"};

    private Prefs prefs; private FeedClient feedClient; private Images images;
    private AmbientView ambient; private HomeView home; private PhotoView photos; private Pager pager; private PageDots dots; private NewsPage news;
    private final List<Page> pages = new ArrayList<>();
    private Bedroom bedroom; private Voice voice; private SamsungTv samsung; private FireTv fire;
    private Handler bg; private final Handler ui = new Handler();
    private JSONObject feed; private String phase = "day"; private int accent = Theme.TEXT;
    private long lastTouch = System.currentTimeMillis(); private int lastMinute = -1;
    private boolean photosOn;
    private ClockFace clockFace; private long clockPeekUntil;
    private ControlCenter cc; private View ccHint; private boolean ccDrag;
    private android.media.AudioManager audio;
    private final Set<String> spoken = new HashSet<>();
    private String forcedPhase = null;     // debug: --es phase <p>|auto
    private Boolean forcedRed = null;      // debug: --es red on|off|auto
    private boolean safe, noEarth;                  // debug: --es safe on → commands are logged, never sent (tests can't touch real Reminders/Spotify/TVs)

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        Tls.install();
        Theme.init(getAssets());
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        prefs = new Prefs(this);
        images = new Images(getFilesDir(), prefs);   // files dir: kept, unlike the cache dir
        HandlerThread t = new HandlerThread("remote"); t.start(); bg = new Handler(t.getLooper());
        samsung = new SamsungTv(prefs); fire = new FireTv(this, prefs.fireTvIp());

        FrameLayout root = new FrameLayout(this);
        ambient = new AmbientView(this); root.addView(ambient, new FrameLayout.LayoutParams(-1, -1));
        pager = new Pager(this);
        home = new HomeView(this, this, images);
        pager.addPage(home, false);
        news = new NewsPage(this, this, images);
        Page[] ps = {
            news,
            new SpotifyPage(this, this, images), new SteadyPage(this, this), new PhotosPage(this, this, images), new RemindersPage(this, this),
            new CalendarPage(this, this),
            new TvPage(this, new TvPage.Remote() {
                public void samsung(String a, TvPage.Status s) { remoteSamsung(a, s); }
                public void fire(String a, TvPage.Status s) { remoteFire(a, s); }
            }),
        };
        for (Page p : ps) { pages.add(p); pager.addPage(p); }
        pager.keepColours(ps[1]);   // Spotify keeps true colours at night so album art stays clear
        root.addView(pager, new FrameLayout.LayoutParams(-1, -1));
        dots = new PageDots(this, ICONS);
        FrameLayout.LayoutParams dl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL); dl.bottomMargin = 18;
        root.addView(dots, dl);
        photos = new PhotoView(this, images); root.addView(photos, new FrameLayout.LayoutParams(-1, -1));
        clockFace = new ClockFace(this); root.addView(clockFace, new FrameLayout.LayoutParams(-1, -1));
        // Control Center: a small grabber in the top-right corner shows where to pull down from.
        ccHint = new View(this);
        android.graphics.drawable.GradientDrawable gh = new android.graphics.drawable.GradientDrawable(); gh.setCornerRadius(3); gh.setColor(0x80FFFFFF); ccHint.setBackground(gh);
        FrameLayout.LayoutParams hl = new FrameLayout.LayoutParams(72, 5, Gravity.TOP | Gravity.RIGHT); hl.topMargin = 9; hl.rightMargin = 44;
        root.addView(ccHint, hl);
        audio = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
        cc = new ControlCenter(this, ccHost);
        root.addView(cc, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);

        ambient.setListener(() -> home.refreshMaterial());
        pager.setListener(new Pager.Listener() {
            public void onPage(int i) { pageChanged(i); }
            public void onScroll(float position) {
                dots.setPosition(position);
                // The Earth belongs to Home. App pages are opaque and simply cover it as they slide in
                // (no alpha fade: fading a view group costs an off-screen pass every frame); once Home is
                // fully off-screen the Earth stops being drawn at all.
                ambient.setVisibility(position < 0.999f && !Theme.red && !noEarth ? View.VISIBLE : View.INVISIBLE);
            }
        });
        bedroom = new Bedroom(this, this);
        applyRotationLock();
        bedroom.setManual(prefs.get("autoBright", "1").equals("1") ? -1 : Float.parseFloat(prefs.get("bright", ".6")));
        voice = new Voice(this);
        new Knock(this, () -> ui.post(this::onKnock));
        feedClient = new FeedClient(prefs, this);
        feedClient.setSaveFile(new java.io.File(getFilesDir(), "feed.json"));
        news.setNews(feedClient.savedNews());
        immersive();
        debug(getIntent());
    }

    /** Rotation: time from the configuration change to the first frame drawn in the new shape. */
    @Override public void onConfigurationChanged(android.content.res.Configuration c) {
        super.onConfigurationChanged(c);
        final long t0 = System.nanoTime();
        // Lay every page out for the new shape now, before the first rotated frame (no visible reflow).
        android.graphics.Point sz = new android.graphics.Point(); getWindowManager().getDefaultDisplay().getSize(sz);
        home.layoutFor(sz.x, sz.y);
        for (int k = 0; k < pages.size(); k++) pages.get(k).layoutFor(sz.x, sz.y, k + 1 == pager.page());
        final View root = getWindow().getDecorView();
        root.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            int n = 0;
            public boolean onPreDraw() {
                if (++n == 1) android.util.Log.i("Glance", "rotate: first frame after " + (System.nanoTime() - t0) / 1000000 + " ms");
                if (n == 3) { root.getViewTreeObserver().removeOnPreDrawListener(this); android.util.Log.i("Glance", "rotate: settled after " + (System.nanoTime() - t0) / 1000000 + " ms"); }
                return true;
            }
        });
    }

    @Override protected void onNewIntent(android.content.Intent i) { super.onNewIntent(i); debug(i); }
    /** Debug hooks over adb: --es phase P, --es red on|off|auto, --ei page N, --es photos on, --es earthHours H. */
    private void debug(android.content.Intent i) {
        if (i == null) return;
        String p = i.getStringExtra("phase");
        if (p != null) { forcedPhase = "auto".equals(p) ? null : p; if (feed != null) onFeed(feed); }
        String rd = i.getStringExtra("red");
        if (rd != null) { forcedRed = "on".equals(rd) ? Boolean.TRUE : "off".equals(rd) ? Boolean.FALSE : null; updateNightMode(nowMinute()); }
        if (i.hasExtra("page")) { int pg = i.getIntExtra("page", 0); lastTouch = System.currentTimeMillis(); ui.postDelayed(() -> { setPhotos(false); pager.go(pg, true); }, 300); }
        if ("on".equals(i.getStringExtra("photos"))) ui.postDelayed(() -> setPhotos(true), 300);
        if (i.hasExtra("safe")) safe = "on".equals(i.getStringExtra("safe"));
        if (i.hasExtra("homelayer")) home.setLayerType("off".equals(i.getStringExtra("homelayer")) ? View.LAYER_TYPE_NONE : View.LAYER_TYPE_HARDWARE, Theme.layerPaint());
        if (i.hasExtra("nodots")) dots.setVisibility("on".equals(i.getStringExtra("nodots")) ? View.INVISIBLE : View.VISIBLE);
        if (i.hasExtra("noearth")) noEarth = "on".equals(i.getStringExtra("noearth"));
        String o = i.getStringExtra("orient");   // test hook: land|port|rland|rport|sensor
        if (o != null) setRequestedOrientation("port".equals(o) ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : "rport".equals(o) ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT
                : "land".equals(o) ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : "rland".equals(o) ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE
                : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
        if (i.hasExtra("ssid")) { forcedSsid = i.getStringExtra("ssid"); if ("auto".equals(forcedSsid)) forcedSsid = null; }
        String ck = i.getStringExtra("clock");   // test hook: on|off|auto
        if (ck != null) { forcedClock = "on".equals(ck) ? Boolean.TRUE : "off".equals(ck) ? Boolean.FALSE : null; clockPeekUntil = 0; updateClockFace(); }
        if ("open".equals(i.getStringExtra("cc"))) ui.postDelayed(() -> { lastTouch = System.currentTimeMillis(); cc.openNow(); }, 300);
        if ("close".equals(i.getStringExtra("cc"))) ui.postDelayed(() -> cc.close(), 300);
        String nw = i.getStringExtra("news");    // test hook: on|off|auto → as if it were (not) the morning news time
        if (nw != null) { forcedNews = "on".equals(nw) ? Boolean.TRUE : "off".equals(nw) ? Boolean.FALSE : null; newsOpened = ""; lastTouch = System.currentTimeMillis() - 60_000; }
        String eh = i.getStringExtra("earthHours");
        if (eh != null) ambient.preview(Double.parseDouble(eh));
    }

    @Override protected void onResume() { super.onResume(); feedClient.start(); ui.removeCallbacks(tick); ui.post(tick); immersive(); }
    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(tick); }
    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) immersive(); }
    @Override public void onBackPressed() { if (cc.isOpen()) cc.close(); else if (photosOn) setPhotos(false); else if (pager.page() == NEWS && news.reading()) news.closeArticle(true); else pager.go(HOME, true); }
    private void immersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }

    // ------------------------------------------------------------------ pages
    private void pageChanged(int i) {
        android.util.Log.i("Glance", "page " + i);
        for (int k = 0; k < pages.size(); k++) { if (k + 1 == i) pages.get(k).onShown(); else pages.get(k).onHidden(); }
        feedClient.setInterval(i == MUSIC ? 3_000 : 30_000);
        if (i == MUSIC || i == REMINDERS) feedClient.refreshSoon(150);
    }
    private void setPhotos(boolean on) {
        if (on == photosOn) return;
        photosOn = on;
        if (on) {
            photos.setVisibility(View.VISIBLE); photos.setAlpha(0f);
            photos.animate().alpha(1f).setDuration(Theme.T_SLOW).setInterpolator(Theme.EASE_INOUT).withLayer().start();
            photos.start(); dots.setVisibility(View.INVISIBLE);
        } else {
            photos.stop(); dots.setVisibility(View.VISIBLE);
            photos.animate().alpha(0f).setDuration(Theme.T_BASE).setInterpolator(Theme.EASE_INOUT).withLayer().withEndAction(() -> photos.setVisibility(View.GONE)).start();
        }
    }

    // ------------------------------------------------------------------ clock, idle, phase
    private final Runnable tick = new Runnable() { public void run() {
        Calendar c = Calendar.getInstance();
        int minute = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        if (minute != lastMinute) {
            boolean first = lastMinute < 0; lastMinute = minute;
            home.tick(!first); photos.tick(); news.tick();
            if (!first) home.rebind();
            if (feed == null || isStale()) setPhase(localPhase(minute));
            updateNightMode(minute);
            clockFace.tick(!first);
            nudges();
        }
        bedroom.update();
        long idle = System.currentTimeMillis() - lastTouch;
        morningNews(minute, idle);
        int rest = newsTime(minute) ? NEWS : HOME;   // where the frame settles when nobody touches it
        long patience = pager.page() == NEWS && news.reading() ? 10 * 60_000 : 90_000;   // a long article needs no touches for a while
        if (!photosOn && idle > patience) { if (pager.page() != rest) pager.go(rest, true); else if (rest == NEWS) news.closeArticle(true); }
        if (cc.isOpen() && idle > 20_000) cc.close();
        updateClockFace();                 // wander back home
        // 6 AM–11 PM (whenever the night clock isn't on): favourites slideshow after 5 minutes untouched.
        if (!photosOn && slideshowWindow() && rest == HOME && !(pager.page() == NEWS && news.reading()) && photos.hasPhotos() && !cc.isOpen() && idle > 5 * 60_000) setPhotos(true);
        if (photosOn && !slideshowWindow()) setPhotos(false);
        ui.postDelayed(this, 1000 - (System.currentTimeMillis() % 1000) + 5);
    } };

    // ---- Morning news: 7–9 AM the News page opens by itself and stays up (favourites wait until 9).
    private Boolean forcedNews = null; private String newsOpened = "";
    private int newsStart() { return mins(prefs.get("newsStart", "07:00")); }
    private int newsEnd() { return mins(prefs.get("newsEnd", "09:00")); }
    private boolean newsHours(int m) { return forcedNews != null ? forcedNews : m >= newsStart() && m < newsEnd(); }
    /** Only with today's news in hand; otherwise the frame behaves as at any other time. */
    private boolean newsTime(int m) { return newsHours(m) && news.hasNews() && news.age() < 6 * 3600_000L && clockFace.getVisibility() != View.VISIBLE; }
    private void morningNews(int m, long idle) {
        if (newsHours(m) || (m >= newsStart() - 10 && m < newsStart())) news.refresh(15 * 60_000);   // ready before 7, then every 15 minutes
        if (!newsTime(m)) return;
        Calendar c = Calendar.getInstance(); String day = c.get(Calendar.YEAR) + "-" + c.get(Calendar.DAY_OF_YEAR);
        if (day.equals(newsOpened) || idle < 20_000 || cc.isOpen()) return;                          // never pulls the page away from someone using it
        newsOpened = day; setPhotos(false); news.startMorning(); pager.go(NEWS, true);
    }

    private boolean isStale() { return feed == null || System.currentTimeMillis() - UI.parse(feed.optString("generatedAt")) > 10 * 60_000; }
    private String localPhase(int m) {
        JSONObject cfg = feed == null ? null : feed.optJSONObject("config");
        int qs = mins(cfg == null ? "22:30" : cfg.optString("quietStart", "22:30")), qe = mins(cfg == null ? "06:30" : cfg.optString("quietEnd", "06:30"));
        boolean quiet = qs > qe ? (m >= qs || m < qe) : (m >= qs && m < qe);
        if (quiet) return "night"; if (m < qe + 150) return "morning"; if (m < 17 * 60) return "day"; return "evening";
    }
    private static int mins(String s) { try { String[] p = s.split(":"); return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]); } catch (Exception e) { return 0; } }
    private int nowMinute() { Calendar c = Calendar.getInstance(); return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE); }

    private void setPhase(String p) {
        if (p.equals(phase) && accent != Theme.TEXT) return;
        phase = p;
        accent = Theme.palette(p)[2];
        bedroom.setPhase(p);
        if ("night".equals(p) && photosOn) setPhotos(false);
    }

    // ---- Night mode: off by day; on a schedule (default 10:00 PM – 6:30 AM, set in Control Center);
    //      the Night mode tile overrides it until the next scheduled change.
    private boolean nightAuto() { return !"0".equals(prefs.get("nightAuto", "1")); }
    private int nightStart() { return mins(prefs.get("nightStart", "22:00")); }
    private int nightEnd() { return mins(prefs.get("nightEnd", "06:30")); }
    private boolean scheduled(int m) { int s = nightStart(), e = nightEnd(); return nightAuto() && (s > e ? (m >= s || m < e) : (m >= s && m < e)); }
    private long nextBoundary() {
        Calendar c = Calendar.getInstance(); long now = c.getTimeInMillis(), best = Long.MAX_VALUE;
        for (int b : new int[]{nightStart(), nightEnd()}) {
            Calendar k = Calendar.getInstance(); k.set(Calendar.HOUR_OF_DAY, b / 60); k.set(Calendar.MINUTE, b % 60); k.set(Calendar.SECOND, 0);
            if (k.getTimeInMillis() <= now) k.add(Calendar.DATE, 1);
            best = Math.min(best, k.getTimeInMillis());
        }
        return best;
    }
    private boolean nightWanted(int minute) {
        android.util.Log.d("Glance", "night? forced=" + forcedRed + " override=" + prefs.get("nightOverride", "") + " until=" + prefs.get("nightOverrideUntil", "0") + " now=" + System.currentTimeMillis() + " auto=" + nightAuto() + " sched=" + scheduled(minute));
        if (forcedRed != null) return forcedRed;
        if (true) return false;   // red night mode removed (user); the night clock covers bedtime
        String o = prefs.get("nightOverride", "");
        long until = Long.parseLong(prefs.get("nightOverrideUntil", "0"));
        if (!o.isEmpty() && (!nightAuto() || System.currentTimeMillis() < until)) return "1".equals(o);
        return scheduled(minute);
    }
    private String fmt(int m) { return String.format(Locale.US, "%02d:%02d", m / 60, m % 60); }
    private final ControlCenter.Host ccHost = new ControlCenter.Host() {
        public float brightness() { return bedroom.level(); }
        public void setBrightness(float v, boolean done) { bedroom.setManual(v); bedroom.update(); if (done) { prefs.put("bright", String.valueOf(v)); prefs.put("autoBright", "0"); } }
        public boolean autoBrightness() { return "1".equals(prefs.get("autoBright", "1")); }
        public void setAutoBrightness(boolean on) { prefs.put("autoBright", on ? "1" : "0"); bedroom.setManual(on ? -1 : Float.parseFloat(prefs.get("bright", ".6"))); }
        public float volume() { int mx = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC); return audio.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) / (float) mx; }
        public void setVolume(float v, boolean done) {
            int mx = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
            audio.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, Math.round(v * mx), done ? android.media.AudioManager.FLAG_PLAY_SOUND : 0);
        }
        public boolean clockMode() { return !"0".equals(prefs.get("clockMode", "1")); }
        public void setClockMode(boolean on) { prefs.put("clockMode", on ? "1" : "0"); updateClockFace(); }
        public boolean slideshow() { return slideshowOn(); }
        public void setSlideshow(boolean on) { prefs.put("slideshow", on ? "1" : "0"); if (!on && photosOn) setPhotos(false); }
        public int clockStart() { return mins(prefs.get("clockStart", "23:00")); }
        public int clockEnd() { return mins(prefs.get("clockEnd", "06:00")); }
        public void setClockStart(int m) { prefs.put("clockStart", fmt(m)); updateClockFace(); }
        public void setClockEnd(int m) { prefs.put("clockEnd", fmt(m)); updateClockFace(); }
        public boolean rotationLocked() { return "1".equals(prefs.get("rotLock", "0")); }
        public void setRotationLocked(boolean on) { prefs.put("rotLock", on ? "1" : "0"); applyRotationLock(); }
        public void screenOff() { bedroom.sleepNow(); }
        public String wifiName() {
            if (forcedSsid != null) return forcedSsid;   // screenshots: don't show the real network name
            try {
                android.net.wifi.WifiInfo w = ((android.net.wifi.WifiManager) getApplicationContext().getSystemService(WIFI_SERVICE)).getConnectionInfo();
                String s = w == null ? null : w.getSSID();
                if (s == null || s.contains("unknown") || w.getNetworkId() == -1) return null;
                return s.replace("\"", "");
            } catch (Exception e) { return null; }
        }
        public void music(String cmd) { MainActivity.this.music(cmd); }
        public void openMusic() { pager.go(MUSIC, true); }
        public void loadArt(String url, android.widget.ImageView into) { images.load(url, 144, 144, into::setImageBitmap); }
        public void controlCenterMoving(boolean moving) { pager.holdLayer(moving); }
        public void controlCenterShown(boolean shown) {
            ccHint.animate().alpha(shown ? 0f : 1f).setDuration(Theme.T_FAST).start(); }
    };

    /** Night clock (11 PM–6 AM by default): only the time. A touch shows the pages for 30 s. */
    private boolean clockWanted() {
        if (!ccHost.clockMode() || forcedClock == Boolean.FALSE) return false;
        if (forcedClock == Boolean.TRUE) return System.currentTimeMillis() > clockPeekUntil;
        int m = nowMinute(), s = ccHost.clockStart(), e = ccHost.clockEnd();
        boolean in = s > e ? (m >= s || m < e) : (m >= s && m < e);
        return in && System.currentTimeMillis() > clockPeekUntil;
    }
    private Boolean forcedClock = null;
    private String forcedSsid = null;   // debug: --es ssid Name
    private boolean slideshowOn() { return !"0".equals(prefs.get("slideshow", "1")); }
    /** Daytime slideshow window = the hours outside the night clock (default 6:00 AM – 11:00 PM). */
    private boolean slideshowWindow() {
        if (!slideshowOn() || clockFace.getVisibility() == View.VISIBLE) return false;
        int m = nowMinute(), s = ccHost.clockEnd(), e = ccHost.clockStart();
        return s < e ? (m >= s && m < e) : (m >= s || m < e);
    }
    /** Rotation lock: keep the current orientation (all four directions otherwise). */
    private void applyRotationLock() {
        if (!"1".equals(prefs.get("rotLock", "0"))) { setRequestedOrientation(android.content.pm.ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR); return; }
        int r = getWindowManager().getDefaultDisplay().getRotation();
        boolean land = getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        int o;
        // this panel is natively portrait (rotation 0 = portrait); map the current rotation to a fixed orientation
        if (land) o = (r == android.view.Surface.ROTATION_90 || r == android.view.Surface.ROTATION_0) ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE;
        else o = (r == android.view.Surface.ROTATION_0 || r == android.view.Surface.ROTATION_90) ? android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT : android.content.pm.ActivityInfo.SCREEN_ORIENTATION_REVERSE_PORTRAIT;
        setRequestedOrientation(o);
    }
    private void updateClockFace() {
        boolean on = clockWanted() && !cc.isOpen();
        bedroom.setKeepLit(on);
        if (on == (clockFace.getVisibility() == View.VISIBLE)) return;
        if (on) {
            if (photosOn) setPhotos(false);
            clockFace.tick(false);
            clockFace.setVisibility(View.VISIBLE); clockFace.setAlpha(0f);
            clockFace.animate().alpha(1f).setDuration(Theme.T_SLOW).setInterpolator(Theme.EASE_INOUT).withLayer().start();
            ccHint.setVisibility(View.INVISIBLE); dots.setVisibility(View.INVISIBLE);
        } else {
            ccHint.setVisibility(View.VISIBLE); dots.setVisibility(View.VISIBLE);
            clockFace.animate().alpha(0f).setDuration(Theme.T_BASE).setInterpolator(Theme.EASE_INOUT).withLayer().withEndAction(() -> clockFace.setVisibility(View.GONE)).start();
        }
    }

    /** Night mode: every page turns red on black, the Earth goes dark. */
    private void updateNightMode(int minute) {
        boolean r = nightWanted(minute);
        if (r == Theme.red) return;
        Theme.red = r;
        pager.setLayerPaint(Theme.layerPaint());
        dots.setLayerPaint(Theme.layerPaint());
        cc.setLayerPaint(Theme.layerPaint()); cc.refresh();
        clockFace.tick(false);
        ((android.graphics.drawable.GradientDrawable) ccHint.getBackground()).setColor(r ? 0x80FF2A1A : 0x80FFFFFF);
        bedroom.setRed(r);
        ambient.setVisibility(!r && pager.page() == HOME ? View.VISIBLE : View.INVISIBLE);
        if (r && photosOn) setPhotos(false);
        if (feed != null) home.bind(feed, phase, accent);
    }

    // ------------------------------------------------------------------ feed
    @Override public void onFeed(JSONObject f) {
        feed = f;
        updateNightMode(nowMinute());
        JSONObject cfg = f.optJSONObject("config");
        if (cfg != null) { bedroom.setWake(cfg.optString("wake", "07:00")); if (cfg.has("lat")) ambient.setHome(cfg.optDouble("lat"), cfg.optDouble("lon")); }
        setPhase(forcedPhase != null ? forcedPhase : f.optString("phase", "day"));
        home.bind(f, phase, accent);
        cc.setMusic(f.optJSONObject("music"));
        for (Page p : pages) p.update(f);
        photos.setPhotos(f.optJSONArray("photos"));
        prefetchPhotos(f.optJSONArray("photos"));
        nudges();
    }
    private String prefetched = ""; private boolean wasOffline;
    /** Keep every favourite (full size for the slideshow + grid thumbnail) on the frame. */
    private void prefetchPhotos(JSONArray p) {
        if (p == null) return;
        String sig = p.toString(); if (sig.equals(prefetched)) return; prefetched = sig;
        List<String> urls = new ArrayList<>();
        for (int i = 0; i < p.length(); i++) urls.add(p.optJSONObject(i).optString("url") + "?w=240");
        for (int i = 0; i < p.length(); i++) urls.add(p.optJSONObject(i).optString("url"));
        images.prefetch(urls);
    }
    @Override public void onOffline(boolean off) {
        if (wasOffline && !off) prefetched = "";   // back online: the next feed resumes any unfinished downloads
        wasOffline = off; home.setOffline(off); }

    /** Spoken gym nudge: once when it's time to leave, once more 20 minutes later. Never in quiet hours. */
    private void nudges() {
        if (feed == null) return;
        JSONObject g = feed.optJSONObject("gym"); if (g == null) return;
        String stage = g.optString("stage"), date = feed.optString("date");
        JSONObject w = g.optJSONObject("workout");
        String name = w == null ? "your workout" : w.optString("name");
        int streak = g.optInt("streak");
        boolean quiet = "night".equals(phase);
        if ("leave".equals(stage) && spoken.add(date + ":leave"))
            voice.say("Time to head to the gym. It's " + name + " today." + (streak > 1 ? " Keep your " + streak + " day streak going." : ""), quiet);
        else if ("late".equals(stage) && spoken.add(date + ":late"))
            voice.say("Still time for " + name + ". Even a short session keeps the streak.", quiet);
    }

    // ------------------------------------------------------------------ touch
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        // Night clock up: a touch shows the pages for 30 seconds.
        if (clockFace.getVisibility() == View.VISIBLE) {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) { lastTouch = System.currentTimeMillis(); bedroom.wake(); clockPeekUntil = lastTouch + 30_000; updateClockFace(); }
            return true;
        }
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && clockWanted() == false && clockPeekUntil > 0) clockPeekUntil = System.currentTimeMillis() + 30_000;
        // Pull down from the top-right corner → Control Center (the pager never sees this gesture).
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN && !cc.isOpen() && !photosOn && !bedroom.isDark()
                && e.getY() < 56 && e.getX() > getWindow().getDecorView().getWidth() * .62f) ccDrag = true;
        if (ccDrag) {
            lastTouch = System.currentTimeMillis(); bedroom.wake();
            cc.dragFromEdge(e);
            if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) ccDrag = false;
            return true;
        }
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            lastTouch = System.currentTimeMillis();
            boolean wasDark = bedroom.isDark();
            bedroom.wake();
            if (wasDark) return true;                                  // first touch in the dark only lights the screen
            if (photosOn) { setPhotos(false); return true; }           // a touch on photos returns to the pages
        }
        return super.dispatchTouchEvent(e);
    }
    private void onKnock() {
        lastTouch = System.currentTimeMillis(); bedroom.wake();
        if (photosOn) setPhotos(false);
        else if (pager.page() != HOME) pager.go(HOME, true);
    }
    @Override public void onDark(boolean dark) {}

    // ------------------------------------------------------------------ actions
    @Override public void go(int page) { pager.go(page, true); }
    @Override public void fetch(String path, FeedClient.Result r) { if ("/glanceNews".equals(path)) feedClient.news(r); else feedClient.get(path, r); }
    @Override public void command(JSONObject cmd) {
        if ("slideshow".equals(cmd.optString("type"))) { if (photos.hasPhotos()) setPhotos(true); return; } if (safe) { android.util.Log.i("Glance", "safe: " + cmd); return; } feedClient.command(cmd); }
    @Override public void openAgenda() { pager.go(CALENDAR, true); }
    @Override public void openTodos() { pager.go(REMINDERS, true); }
    @Override public void openMusic() { pager.go(MUSIC, true); }
    @Override public void openSteady() { pager.go(STEADY, true); }
    @Override public void openMap() { pager.go(CALENDAR, true); }
    @Override public void tickTodo(String id) { try { command(new JSONObject().put("type", "todoDone").put("id", id)); } catch (JSONException ignored) {} }
    @Override public void music(String cmd) { try { command(new JSONObject().put("type", "spotify").put("cmd", new JSONObject().put("type", cmd))); } catch (JSONException ignored) {} }

    private void remoteSamsung(final String a, final TvPage.Status s) {
        if (safe) { android.util.Log.i("Glance", "safe: samsung " + a); s.done(true, null); return; }
        bg.post(() -> {
            try {
                if ("power".equals(a)) { samsung.wake(); samsung.key("KEY_POWER"); }
                else if (a.startsWith("app:")) samsung.launch(a.substring(4));
                else samsung.key(a);
                s.done(true, null);
            } catch (Exception e) { s.done(false, "The TV didn't answer. Is it on the same Wi-Fi?"); }
        });
    }
    private void remoteFire(final String a, final TvPage.Status s) {
        if (safe) { android.util.Log.i("Glance", "safe: fire " + a); s.done(true, null); return; }
        bg.post(() -> {
            try {
                switch (a) {
                    case "up": fire.key(19); break; case "down": fire.key(20); break; case "left": fire.key(21); break; case "right": fire.key(22); break;
                    case "ok": fire.key(23); break; case "back": fire.key(4); break; case "home": fire.key(3); break; case "playpause": fire.key(85); break;
                    case "sleep": fire.key(223); break;
                    case "movie": fire.key(224); fire.key(3); ui.post(() -> music("pause")); break;
                }
                s.done(true, null);
            } catch (Exception e) { s.done(false, "Fire TV didn't answer. Accept the prompt on the TV the first time."); }
        });
    }

    @Override protected void onDestroy() { voice.shutdown(); super.onDestroy(); }
}
