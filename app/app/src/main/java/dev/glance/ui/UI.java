package dev.glance.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Small factory helpers so screens read like layout, not boilerplate. */
public final class UI {
    private UI() {}

    public static TextView text(Context c, float size, Typeface face, int color) {
        TextView t = new TextView(c);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, size);
        t.setTypeface(face); t.setTextColor(color);
        t.setIncludeFontPadding(false);
        t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }
    public static TextView label(Context c, String s, int color) {
        TextView t = text(c, Theme.LABEL, Theme.medium(), color);
        t.setText(spaced(s));
        return t;
    }
    /** Letter-spacing needs API 21; hair spaces between letters give the same tracked-caps look. */
    public static String spaced(String s) {
        String u = s.toUpperCase(Locale.US); StringBuilder b = new StringBuilder();
        for (int i = 0; i < u.length(); i++) { b.append(u.charAt(i)); if (i < u.length() - 1) b.append('\u200A'); }
        return b.toString();
    }
    public static LinearLayout row(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }
    public static LinearLayout col(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    public static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    public static LinearLayout.LayoutParams lp(int w, int h, int top) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h); p.topMargin = top; return p; }
    public static LinearLayout.LayoutParams lpl(int w, int h, int left) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h); p.leftMargin = left; return p; }
    public static FrameLayout.LayoutParams at(int w, int h, int x, int y) { FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h); p.leftMargin = x; p.topMargin = y; return p; }
    public static View space(Context c) { return new View(c); }

    public static LinearLayout card(Context c) {
        LinearLayout l = col(c);
        l.setBackground(new GlassDrawable(Theme.RADIUS_CARD));
        l.setPadding(28, 24, 28, 24);
        return l;
    }

    // ---- time ----
    public static long parse(String iso) {
        if (iso == null) return 0;
        try {
            if (iso.length() == 10) { SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.US); return f.parse(iso).getTime(); }
            String s = iso.replace("Z", "+0000");
            s = s.replaceAll("\\.\\d+", "");
            if (s.matches(".*[+-]\\d\\d:\\d\\d$")) s = s.substring(0, s.length() - 3) + s.substring(s.length() - 2);
            if (s.length() == 16) s = s + ":00";
            SimpleDateFormat f = new SimpleDateFormat(s.length() > 19 ? "yyyy-MM-dd'T'HH:mm:ssZ" : "yyyy-MM-dd'T'HH:mm:ss", Locale.US);
            return f.parse(s).getTime();
        } catch (Exception e) { return 0; }
    }
    public static String hm(long t) { return new SimpleDateFormat("h:mm", Locale.US).format(new Date(t)); }
    public static String hma(long t) { return new SimpleDateFormat("h:mm a", Locale.US).format(new Date(t)); }
    public static String clock12(Calendar c) { int h = c.get(Calendar.HOUR); if (h == 0) h = 12; return h + ":" + String.format(Locale.US, "%02d", c.get(Calendar.MINUTE)); }
    public static String ampm(Calendar c) { return c.get(Calendar.AM_PM) == Calendar.AM ? "AM" : "PM"; }
    public static String dateLine(Calendar c) { return new SimpleDateFormat("EEEE, MMMM d", Locale.US).format(c.getTime()); }
    /** "in 25 min", "in 1 h 10 min", "now" */
    public static String until(long ms) {
        long m = Math.round(ms / 60000.0);
        if (m <= 0) return "now";
        if (m < 60) return "in " + m + " min";
        long h = m / 60, r = m % 60;
        return "in " + h + " h" + (r > 0 ? " " + r + " min" : "");
    }
    public static String hhmmTo12(String hhmm) {
        try { String[] p = hhmm.split(":"); int h = Integer.parseInt(p[0]); String ap = h >= 12 ? "PM" : "AM"; h = h % 12; if (h == 0) h = 12; return h + ":" + p[1] + " " + ap; } catch (Exception e) { return hhmm; }
    }
}
