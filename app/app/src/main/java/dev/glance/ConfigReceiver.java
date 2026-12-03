package dev.glance;

import android.content.*;
import dev.glance.data.Prefs;

/** One-time setup over adb: am broadcast -a dev.glance.CONFIG --es feedUrl https://… --es key … */
public class ConfigReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        Prefs p = new Prefs(c);
        for (String k : new String[]{"feedUrl", "key", "hubUrl", "hubKey", "samsungIp", "samsungMac", "samsungToken", "samsungName", "fireTvIp"}) {
            String v = i.getStringExtra(k); if (v != null) p.put(k, v);
        }
        setResultData("ok");
    }
}
