package dev.glance.ui;

import android.content.Context;
import android.view.Gravity;
import android.widget.*;
import java.util.Calendar;

/** Night clock, like iPhone StandBy: just the time (and a quiet date) on black. Drifts a few px each minute against burn-in. */
public class ClockFace extends FrameLayout {
    private final ClockView clock; private final TextView date; private final LinearLayout col;
    public ClockFace(Context c) {
        super(c);
        setBackgroundColor(0xFF000000);
        col = UI.col(c); col.setGravity(Gravity.CENTER_HORIZONTAL);
        clock = new ClockView(c, 240); clock.setCentered(true);
        col.addView(clock, UI.lp(-1, -2));
        date = UI.text(c, 26, Theme.medium(), Theme.TEXT_2); date.setGravity(Gravity.CENTER);
        col.addView(date, UI.lp(-1, -2, 4));
        addView(col, new LayoutParams(-1, -2, Gravity.CENTER));
        setVisibility(GONE);
    }
    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { super.onSizeChanged(w, h, ow, oh); clock.setSize(w > h ? 240 : 200); }
    public void tick(boolean animate) {
        Calendar now = Calendar.getInstance();
        clock.setTime(UI.clock12(now), animate);
        date.setText(UI.dateLine(now));
        int text = Theme.red ? 0xFFE0281C : 0xFFF2F2F7;
        clock.setColor(Theme.alpha(text, Theme.red ? .9f : .85f)); date.setTextColor(Theme.alpha(text, .5f));
        if (animate) { col.setTranslationX((float) (Math.random() * 40 - 20)); col.setTranslationY((float) (Math.random() * 30 - 15)); }
    }
}
