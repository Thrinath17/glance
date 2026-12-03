package dev.glance.ui;

import android.content.Context;
import android.view.Gravity;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;

/** Weather under the clock: icon, big temperature, condition, high/low, and the next hours. */
public class WeatherView extends LinearLayout {
    private final IconView icon;
    private final TextView temp, cond, range;
    private final LinearLayout hours;
    private final TextView uvVal, uvLevel, uvWhen, rise, set;
    private final LinearLayout stats;

    public WeatherView(Context c) {
        super(c);
        setOrientation(VERTICAL);
        LinearLayout top = UI.row(c);
        icon = new IconView(c, "sun", 52);
        top.addView(icon, UI.lp(64, 64));
        temp = UI.text(c, Theme.DISPLAY, Theme.light(), Theme.TEXT);
        top.addView(temp, UI.lpl(-2, -2, 14));
        LinearLayout meta = UI.col(c);
        cond = UI.text(c, Theme.BODY, Theme.regular(), Theme.TEXT);
        range = UI.text(c, Theme.META, Theme.regular(), Theme.TEXT_2);
        meta.addView(cond); meta.addView(range, UI.lp(-2, -2, 6));
        top.addView(meta, UI.lpl(-2, -2, 22));
        addView(top);

        // UV · sunrise · sunset: one quiet row of facts, each led by its icon.
        stats = UI.row(c);
        stats.addView(new IconView(c, "sun", 22).color(Theme.TEXT_2), UI.lp(26, 26));
        uvVal = UI.text(c, Theme.META, Theme.regular(), Theme.TEXT); stats.addView(uvVal, UI.lpl(-2, -2, 8));
        uvLevel = UI.text(c, Theme.META, Theme.medium(), Theme.TEXT); stats.addView(uvLevel, UI.lpl(-2, -2, 6));
        uvWhen = UI.text(c, Theme.META, Theme.regular(), Theme.TEXT_3); stats.addView(uvWhen, UI.lpl(-2, -2, 6));
        stats.addView(new IconView(c, "sunrise", 26).color(Theme.TEXT_2), UI.lpl(30, 28, 30));
        rise = UI.text(c, Theme.META, Theme.regular(), Theme.TEXT); stats.addView(rise, UI.lpl(-2, -2, 8));
        stats.addView(new IconView(c, "sunset", 26).color(Theme.TEXT_2), UI.lpl(30, 28, 26));
        set = UI.text(c, Theme.META, Theme.regular(), Theme.TEXT); stats.addView(set, UI.lpl(-2, -2, 8));
        addView(stats, UI.lp(-2, -2, 22));

        hours = UI.row(c);
        addView(hours, UI.lp(-2, -2, 30));
    }

    private void bindStats(JSONObject w) {
        JSONObject uv = w.optJSONObject("uv"), sun = w.optJSONObject("sun");
        if (uv != null) {
            int v = uv.optInt("value");
            uvVal.setText("UV " + v);
            uvLevel.setText(uv.optString("level")); uvLevel.setTextColor(Theme.uv(v));
            String when = uv.optString("when");
            uvWhen.setText("tomorrow".equals(when) ? "tomorrow" : "today".equals(when) ? "peak today" : "");
        }
        uvVal.setVisibility(uv != null ? VISIBLE : GONE); uvLevel.setVisibility(uv != null ? VISIBLE : GONE); uvWhen.setVisibility(uv != null ? VISIBLE : GONE);
        stats.getChildAt(0).setVisibility(uv != null ? VISIBLE : GONE);
        rise.setText(sun != null && !sun.isNull("sunrise") ? UI.hma(UI.parse(sun.optString("sunrise"))) : "—");
        set.setText(sun != null && !sun.isNull("sunset") ? UI.hma(UI.parse(sun.optString("sunset"))) : "—");
    }

    public void bind(JSONObject w) {
        if (w == null) { setVisibility(INVISIBLE); return; }
        setVisibility(VISIBLE);
        icon.setIcon(w.optString("icon", "cloud"));
        temp.setText(w.optInt("temp") + "°");
        cond.setText(w.optString("label"));
        String r = "H " + w.optInt("high") + "°   L " + w.optInt("low") + "°";
        int rain = w.optInt("rainChance", 0);
        if (rain >= 30) r += "   ·   " + rain + "% rain";
        range.setText(r);
        bindStats(w);
        hours.removeAllViews();
        JSONArray h = w.optJSONArray("hourly");
        if (h == null) return;
        for (int i = 0; i < Math.min(5, h.length()); i++) {
            JSONObject x = h.optJSONObject(i);
            LinearLayout col = UI.col(getContext()); col.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView t = UI.text(getContext(), Theme.LABEL + 1, Theme.medium(), Theme.TEXT_3);
            long ms = UI.parse(x.optString("t"));
            java.util.Calendar cal = java.util.Calendar.getInstance(); cal.setTimeInMillis(ms);
            int hr = cal.get(java.util.Calendar.HOUR); if (hr == 0) hr = 12;
            t.setText(hr + (cal.get(java.util.Calendar.AM_PM) == 0 ? "a" : "p"));
            col.addView(t);
            col.addView(new IconView(getContext(), x.optString("icon"), 26).color(Theme.TEXT_2), UI.lp(34, 34, 8));
            TextView v = UI.text(getContext(), Theme.META, Theme.regular(), Theme.TEXT);
            v.setText(x.optInt("temp") + "°");
            col.addView(v, UI.lp(-2, -2, 8));
            hours.addView(col, UI.lpl(64, -2, i == 0 ? 0 : 18));
        }
    }
}
