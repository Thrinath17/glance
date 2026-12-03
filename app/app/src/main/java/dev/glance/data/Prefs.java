package dev.glance.data;

import android.content.Context;
import android.content.SharedPreferences;

/** Frame settings, written once over adb (ConfigReceiver). Nothing here is shown or edited on screen. */
public final class Prefs {
    private final SharedPreferences sp;
    public Prefs(Context c) { sp = c.getSharedPreferences("glance", Context.MODE_PRIVATE); }
    public String feedUrl() { return sp.getString("feedUrl", ""); }
    public String key() { return sp.getString("key", "dev-key"); }
    /** The Mac hub (Apple data). feedUrl/key are the cloud. */
    public String hubUrl() { return sp.getString("hubUrl", ""); }
    public String hubKey() { return sp.getString("hubKey", "dev-key"); }
    public String samsungIp() { return sp.getString("samsungIp", ""); }
    public String samsungMac() { return sp.getString("samsungMac", ""); }
    public String samsungToken() { return sp.getString("samsungToken", ""); }
    public String samsungName() { return sp.getString("samsungName", "Glance"); }
    public String fireTvIp() { return sp.getString("fireTvIp", ""); }
    public String get(String k, String d) { return sp.getString(k, d); }
    public void put(String k, String v) { sp.edit().putString(k, v).apply(); }
    public void putToken(String t) { put("samsungToken", t); }
}
