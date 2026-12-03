package dev.glance.ui;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;
import android.widget.*;
import org.json.JSONObject;

/** TV remote page: Samsung on the left, Fire TV d-pad on the right. Commands run off the UI thread. */
public class TvPage extends Page {
    public interface Remote { void samsung(String action, Status s); void fire(String action, Status s); }
    public interface Status { void done(boolean ok, String msg); }
    private final Remote remote; private final TextView sStatus, fStatus;
    private View samCard, fireCard;
    @Override protected void layout(int w, int h) {
        if (w > h) { put(samCard, 96, 176, 520, -2); put(fireCard, 664, 176, 520, -2); }
        else { put(samCard, 96, 176, w - 192, -2); put(fireCard, 96, 640, w - 192, -2); }
    }

    public TvPage(Context c, Remote remote) {
        super(c, null, 0xFF0B0B0F); this.remote = remote;
        FrameLayout panel = this;
        TextView t = UI.text(c, Theme.DISPLAY, Theme.light(), Theme.TEXT); t.setText("TV"); panel.addView(t, UI.at(-2, -2, 96, 72));

        // Samsung
        LinearLayout sam = UI.card(c); sam.setPadding(32, 28, 32, 32);
        sam.addView(UI.label(c, "Samsung TV", Theme.TEXT_2));
        LinearLayout r1 = UI.row(c);
        r1.addView(btn(c, "power", 0x33FF5A4D, () -> remote.samsung("power", st(true))), UI.lp(88, 88));
        r1.addView(btn(c, "voldown", 0, () -> remote.samsung("KEY_VOLDOWN", st(true))), UI.lpl(76, 76, 28));
        r1.addView(btn(c, "mute", 0, () -> remote.samsung("KEY_MUTE", st(true))), UI.lpl(76, 76, 12));
        r1.addView(btn(c, "volup", 0, () -> remote.samsung("KEY_VOLUP", st(true))), UI.lpl(76, 76, 12));
        sam.addView(r1, UI.lp(-2, -2, 24));
        LinearLayout r2 = UI.row(c);
        r2.addView(btn(c, "home", 0, () -> remote.samsung("KEY_HOME", st(true))), UI.lp(76, 76));
        r2.addView(btn(c, "input", 0, () -> remote.samsung("KEY_SOURCE", st(true))), UI.lpl(76, 76, 12));
        r2.addView(btn(c, "back", 0, () -> remote.samsung("KEY_RETURN", st(true))), UI.lpl(76, 76, 12));
        sam.addView(r2, UI.lp(-2, -2, 16));
        LinearLayout apps = UI.row(c);
        String[][] list = {{"YouTube", "app:111299001912"}, {"Netflix", "app:3201907018807"}, {"Prime", "app:3201910019365"}, {"Spotify", "app:3201606009684"}};
        for (int i = 0; i < list.length; i++) { final String[] a = list[i]; apps.addView(chip(c, a[0], () -> remote.samsung(a[1], st(true))), UI.lpl(-2, 56, i == 0 ? 0 : 10)); }
        sam.addView(apps, UI.lp(-2, -2, 24));
        sStatus = UI.text(c, Theme.META, Theme.regular(), Theme.TEXT_3); sam.addView(sStatus, UI.lp(-1, -2, 20));
        panel.addView(sam, UI.at(520, -2, 96, 176)); samCard = sam;

        // Fire TV
        LinearLayout fire = UI.card(c); fire.setPadding(32, 28, 32, 32);
        fire.addView(UI.label(c, "Fire TV", Theme.TEXT_2));
        LinearLayout fr = UI.row(c);
        fr.addView(new DPad(c, a -> remote.fire(a, st(false))), UI.lp(244, 244));
        LinearLayout side = UI.col(c);
        side.addView(btn(c, "back", 0, () -> remote.fire("back", st(false))), UI.lp(76, 76));
        side.addView(btn(c, "home", 0, () -> remote.fire("home", st(false))), UI.lp(76, 76, 12));
        side.addView(btn(c, "play", 0, () -> remote.fire("playpause", st(false))), UI.lp(76, 76, 12));
        fr.addView(side, UI.lpl(-2, -2, 36));
        fire.addView(fr, UI.lp(-2, -2, 20));
        LinearLayout scenes = UI.row(c);
        scenes.addView(chip(c, "Movie night", () -> remote.fire("movie", st(false))), UI.lp(-2, 56));
        scenes.addView(chip(c, "Sleep TV", () -> remote.fire("sleep", st(false))), UI.lpl(-2, 56, 10));
        fire.addView(scenes, UI.lp(-2, -2, 22));
        fStatus = UI.text(c, Theme.META, Theme.regular(), Theme.TEXT_3); fire.addView(fStatus, UI.lp(-1, -2, 16));
        panel.addView(fire, UI.at(520, -2, 664, 176)); fireCard = fire;
    }

    private Status st(boolean samsung) {
        final TextView v = samsung ? sStatus : fStatus;
        return (ok, msg) -> post(() -> { v.setText(msg == null ? "" : msg); v.setTextColor(ok ? Theme.TEXT_3 : Theme.WARN); });
    }
    static IconView btn(Context c, String icon, int fill, Runnable r) {
        IconView v = new IconView(c, icon, 28).circle(fill != 0 ? fill : 0x14FFFFFF).ring(true);
        Motion.pressable(v, r); return v;
    }
    static TextView chip(Context c, String s, Runnable r) {
        TextView t = UI.text(c, Theme.META, Theme.regular(), Theme.TEXT); t.setText(s); t.setGravity(android.view.Gravity.CENTER);
        t.setSingleLine(false); t.setMaxLines(1); t.setEllipsize(null); t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Theme.META - 1); t.setPadding(22, 0, 22, 0); t.setBackground(new GlassDrawable(28)); Motion.pressable(t, r); return t;
    }
    @Override protected String signature(JSONObject f) { return "tv"; }
    @Override protected void bind(JSONObject f) {}

    /** Circular d-pad: four wedges and an OK button, each lights while pressed. */
    static class DPad extends View {
        interface Cb { void press(String a); }
        final Cb cb; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); String down;
        DPad(Context c, Cb cb) { super(c); this.cb = cb; }
        String hit(float x, float y) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, dx = x - cx, dy = y - cy;
            if (Math.hypot(dx, dy) < 46) return "ok";
            if (Math.abs(dx) > Math.abs(dy)) return dx > 0 ? "right" : "left";
            return dy > 0 ? "down" : "up";
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) { down = hit(e.getX(), e.getY()); invalidate(); }
            if (e.getAction() == MotionEvent.ACTION_UP) { if (down != null) cb.press(down); down = null; invalidate(); }
            if (e.getAction() == MotionEvent.ACTION_CANCEL) { down = null; invalidate(); }
            return true;
        }
        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = Math.min(cx, cy) - 1;
            p.setStyle(Paint.Style.FILL); p.setColor(0x14FFFFFF); c.drawCircle(cx, cy, r, p);
            if (down != null && !"ok".equals(down)) {
                p.setColor(0x1FFFFFFF); RectF o = new RectF(cx - r, cy - r, cx + r, cy + r);
                float start = "right".equals(down) ? -45 : "down".equals(down) ? 45 : "left".equals(down) ? 135 : 225;
                c.drawArc(o, start, 90, true, p);
            }
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(1); p.setColor(Theme.GLASS_TOP); c.drawCircle(cx, cy, r, p);
            p.setStyle(Paint.Style.FILL); p.setColor("ok".equals(down) ? 0x3DFFFFFF : 0x24FFFFFF); c.drawCircle(cx, cy, 44, p);
            p.setTypeface(Theme.medium()); p.setTextSize(15); p.setTextAlign(Paint.Align.CENTER); p.setColor(Theme.TEXT); c.drawText("OK", cx, cy + 5, p);
            Icons.draw(c, "up", cx - 16, cy - r + 18, 32, Theme.TEXT_2); Icons.draw(c, "down", cx - 16, cy + r - 50, 32, Theme.TEXT_2);
            Icons.draw(c, "left", cx - r + 18, cy - 16, 32, Theme.TEXT_2); Icons.draw(c, "right", cx + r - 50, cy - 16, 32, Theme.TEXT_2);
        }
    }
}
