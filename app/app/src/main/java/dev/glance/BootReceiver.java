package dev.glance;

import android.content.*;

/** Start Glance when the frame boots (it is also the HOME app, this is belt and braces). */
public class BootReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        c.startActivity(new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }
}
