package dev.glance.sys;

import android.content.Context;
import android.hardware.*;

/** Two knocks on the frame within 700 ms → callback. High-pass filtered accelerometer. */
public class Knock implements SensorEventListener {
    public interface Cb { void knock(); }
    private final Cb cb; private final float[] g = new float[3];
    private long last = 0, armedAt = 0; private int warm = 0;
    public Knock(Context c, Cb cb) {
        this.cb = cb;
        SensorManager sm = (SensorManager) c.getSystemService(Context.SENSOR_SERVICE);
        Sensor s = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        if (s != null) sm.registerListener(this, s, SensorManager.SENSOR_DELAY_GAME);
    }
    @Override public void onSensorChanged(SensorEvent e) {
        float m = 0;
        for (int i = 0; i < 3; i++) { g[i] = g[i] * .85f + e.values[i] * .15f; float d = e.values[i] - g[i]; m += d * d; }
        if (warm++ < 30) return;
        long now = System.currentTimeMillis();
        if (m > 2.2f && now - last > 120) {
            if (armedAt != 0 && now - armedAt < 700) { armedAt = 0; cb.knock(); }
            else armedAt = now;
            last = now;
        }
    }
    @Override public void onAccuracyChanged(Sensor s, int a) {}
}
