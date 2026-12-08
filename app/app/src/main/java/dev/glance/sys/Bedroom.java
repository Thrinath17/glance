package dev.glance.sys;

import android.app.Activity;
import android.content.Context;
import android.hardware.*;
import android.view.WindowManager;
import java.io.FileWriter;

/**
 * Light: picks the backlight level from the phase of the day and the room's light sensor,
 * ramps it smoothly, turns the backlight fully off when the bedroom goes dark at night,
 * and runs a 30-minute sunrise before wake time.
 */
public class Bedroom implements SensorEventListener {
    public interface Listener { void onDark(boolean dark); }
    private final Activity a; private final Listener l;
    private float lux = 50, shown = -1;
    private boolean hasLux;          // this frame's light sensor may never report; then night uses idle time
    private long lastWake = System.currentTimeMillis();
    private long darkSince = 0, wokeUntil = 0;
    private boolean dark;
    private String phase = "day";
    private int wakeMin = 7 * 60;
    private static final String[] BACKLIGHT = {"/sys/class/disp/disp/attr/lcdbl"};

    public Bedroom(Activity a, Listener l) {
        this.a = a; this.l = l;
        SensorManager sm = (SensorManager) a.getSystemService(Context.SENSOR_SERVICE);
        Sensor s = sm.getDefaultSensor(Sensor.TYPE_LIGHT);
        if (s != null) sm.registerListener(this, s, SensorManager.SENSOR_DELAY_NORMAL);
    }
    public void setPhase(String p) { phase = p; }
    private boolean red;
    private boolean keepLit;   // night clock showing: stay at the lowest level instead of turning off
    public void setKeepLit(boolean k) { keepLit = k; }
    private float manual = -1;   // user's brightness (Control Center); -1 = automatic
    public void setManual(float v) { manual = v; }
    public float level() { return shown < 0 ? .5f : shown; }
    /** Night mode (9 PM on): a dim, steady level until quiet hours take over. */
    public void setRed(boolean r) { red = r; }
    public void setWake(String hhmm) { try { String[] x = hhmm.split(":"); wakeMin = Integer.parseInt(x[0]) * 60 + Integer.parseInt(x[1]); } catch (Exception ignored) {} }
    /** A touch at night lights the screen for 15 s. */
    private boolean sleeping;   // "screen off" from Control Center: backlight off until the next touch
    public void sleepNow() { sleeping = true; wokeUntil = 0; shown = 0; apply(0f); raw(0); }
    public void wake() { sleeping = false; lastWake = System.currentTimeMillis(); wokeUntil = lastWake + 15_000; if (dark) { dark = false; l.onDark(false); } update(); }
    public boolean isDark() { return dark || sleeping; }
    public float lux() { return lux; }

    @Override public void onSensorChanged(SensorEvent e) { hasLux = true; lux = lux * .7f + e.values[0] * .3f; }
    @Override public void onAccuracyChanged(Sensor s, int a) {}

    /** Call about once a second. */
    public void update() {
        if (sleeping) { apply(0f); return; }
        long now = System.currentTimeMillis();
        java.util.Calendar c = java.util.Calendar.getInstance();
        int m = c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE);
        float target;
        boolean woke = now < wokeUntil;
        if ("night".equals(phase)) {
            int toWake = (wakeMin - m + 1440) % 1440;
            if (toWake <= 30) { target = .02f + (1f - toWake / 30f) * .6f; darkSince = 0; }   // sunrise
            else {
                target = woke ? (manual >= 0 ? Math.max(.02f, manual) : .12f) : .02f;
                boolean roomDark = hasLux ? lux < 3 : now - lastWake > 120_000;
                if (roomDark && !woke) { if (darkSince == 0) darkSince = now; } else darkSince = 0;
                boolean shouldDark = darkSince != 0 && now - darkSince > (hasLux ? 30_000 : 0);
                if (shouldDark != dark) { dark = shouldDark; l.onDark(dark); }
                if (keepLit && dark) { dark = false; l.onDark(false); }
                if (keepLit) darkSince = 0;
                if (dark) target = 0f;
            }
        } else {
            if (dark) { dark = false; l.onDark(false); }
            if (manual >= 0) { target = Math.max(.02f, manual); if (shown < 0) shown = target; shown += (target - shown) * .35f; if (Math.abs(target - shown) < .003f) shown = target; apply(shown); return; }
            if (red) { target = .10f; if (shown < 0) shown = target; shown += (target - shown) * .15f; if (Math.abs(target - shown) < .003f) shown = target; apply(shown); return; }
            // 1 lux→0, 1000 lux→1. Without a sensor: a comfortable fixed level per phase.
            float byLux = hasLux ? (float) Math.min(1, Math.max(0, Math.log10(Math.max(1, lux)) / 3.0)) : ("morning".equals(phase) ? .55f : .6f);
            float lo = "evening".equals(phase) ? .18f : .30f, hi = "evening".equals(phase) ? .65f : 1f;
            target = lo + (hi - lo) * byLux;
        }
        if (shown < 0) shown = target;
        shown += (target - shown) * .15f;   // ~1 s exponential ramp
        if (Math.abs(target - shown) < .003f) shown = target;
        apply(shown);
    }

    private float lastApplied = -2;
    private void apply(float v) {
        if (Math.abs(v - lastApplied) < .004f) return;
        lastApplied = v;
        WindowManager.LayoutParams lp = a.getWindow().getAttributes();
        lp.screenBrightness = Math.max(.01f, v);
        a.getWindow().setAttributes(lp);
        if (v <= 0.001f) raw(0); else if (lastRawOff) raw(Math.max(8, Math.round(v * 255)));
    }
    private boolean lastRawOff;
    /** Real backlight off needs the sysfs node (made writable at boot by the setup script). */
    private void raw(int value) {
        for (String p : BACKLIGHT) {
            try { FileWriter w = new FileWriter(p); w.write(String.valueOf(value)); w.close(); lastRawOff = value == 0; return; } catch (Exception ignored) {}
        }
    }
}
