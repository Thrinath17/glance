package dev.glance.ui;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import org.json.*;
import java.util.*;

/**
 * Apple Reminders, as on the iPhone (read from iCloud via the Mac, every change written back):
 * lists in their colours, tap a circle to complete, "New Reminder" to add, press and hold to delete.
 */
public class RemindersPage extends Page {
    static final int BG = 0xFF000000, MUTED = 0xFF8E8E93, RED = 0xFFFF453A;
    private final TextView title, count, empty;
    private final ScrollView scroll;
    private final LinearLayout colA, colB, body;
    private final Set<String> gone = new HashSet<>();
    private final List<JSONObject> added = new ArrayList<>();   // shown until the feed has them
    private String defaultList = "Reminders"; private int defaultColor = 0xFFFF9F0A;
    private View armed;   // row showing its Delete button

    public RemindersPage(Context c, Actions a) {
        super(c, a, BG);
        title = UI.text(c, 46, Theme.semibold(), Theme.TEXT); addView(title);
        count = UI.text(c, 46, Theme.semibold(), MUTED); count.setGravity(Gravity.RIGHT); addView(count);
        scroll = new ScrollView(c); scroll.setVerticalScrollBarEnabled(false); scroll.setOverScrollMode(OVER_SCROLL_NEVER);
        body = UI.row(c); body.setGravity(Gravity.TOP);
        colA = UI.col(c); colB = UI.col(c);
        body.addView(colA); body.addView(colB);
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));
        addView(scroll);
        empty = UI.text(c, 26, Theme.regular(), MUTED); empty.setGravity(Gravity.CENTER); addView(empty);
        // any touch outside the armed row hides its Delete button
        scroll.setOnTouchListener((v, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_DOWN) disarm(); return false; });
        setOnTouchListener((v, e) -> { if (e.getActionMasked() == MotionEvent.ACTION_DOWN) disarm(); return false; });
    }
    @Override protected void layout(int w, int h) {
        put(title, 64, 48, w - 300, -2); put(count, w - 64 - 200, 48, 200, -2);
        put(scroll, 64, 130, w - 128, h - 130 - 70); put(empty, 0, h / 2 + 40, w, -2);
        boolean two = w > h;
        int cw = two ? (w - 128 - 48) / 2 : w - 128;
        colA.setLayoutParams(new LinearLayout.LayoutParams(cw, -2));
        LinearLayout.LayoutParams lb = new LinearLayout.LayoutParams(cw, -2); lb.leftMargin = 48; colB.setLayoutParams(lb);
        colB.setVisibility(two ? VISIBLE : GONE);
    }
    @Override protected String signature(JSONObject f) { return part(f, "todos"); }
    @Override protected void bind(JSONObject f) {
        JSONArray t = f.optJSONArray("todos");
        List<JSONObject> items = new ArrayList<>();
        Set<String> titles = new HashSet<>();
        for (int i = 0; t != null && i < t.length(); i++) { JSONObject x = t.optJSONObject(i); if (!gone.contains(x.optString("id"))) { items.add(x); titles.add(x.optString("title")); } }
        for (Iterator<JSONObject> it = added.iterator(); it.hasNext(); ) { JSONObject x = it.next(); if (titles.contains(x.optString("title"))) it.remove(); else items.add(x); }
        LinkedHashMap<String, List<JSONObject>> groups = new LinkedHashMap<>();
        for (JSONObject x : items) { String l = x.optString("list", "Reminders"); if (!groups.containsKey(l)) groups.put(l, new ArrayList<>()); groups.get(l).add(x); }
        if (!items.isEmpty()) { defaultList = items.get(0).optString("list", "Reminders"); defaultColor = parse(items.get(0).optString("color"), 0xFFFF9F0A); }
        boolean single = groups.size() <= 1;
        // One list: the page is that list (title in its colour, no repeated header). Several: "All", grouped.
        title.setText(single ? defaultList : "All"); title.setTextColor(single ? defaultColor : Theme.TEXT);
        count.setText(items.isEmpty() ? "" : String.valueOf(items.size()));
        boolean ok = f.optJSONObject("sources") == null || f.optJSONObject("sources").optBoolean("reminders", true);
        empty.setVisibility(items.isEmpty() ? VISIBLE : GONE);
        empty.setText(ok ? "All done" : "Can't reach Apple Reminders on your Mac");
        colA.removeAllViews(); colB.removeAllViews(); armed = null;
        boolean two = colB.getVisibility() == VISIBLE;
        int half = two && items.size() > 7 ? (items.size() + groups.size() + 2) / 2 : Integer.MAX_VALUE, n = 0;
        for (Map.Entry<String, List<JSONObject>> g : groups.entrySet()) {
            int color = parse(g.getValue().get(0).optString("color"), 0xFF0A84FF);
            LinearLayout col = n >= half ? colB : colA;
            if (!single) { TextView h = UI.text(getContext(), 24, Theme.semibold(), color); h.setText(g.getKey()); col.addView(h, UI.lp(-2, -2, col.getChildCount() == 0 ? 0 : 22)); n++; }
            for (JSONObject x : g.getValue()) { col = n >= half ? colB : colA; col.addView(row(x, color), UI.lp(-1, 72)); n++; }
        }
        (colB.getChildCount() > 0 ? colB : colA).addView(newRow(), UI.lp(-1, 72, 6));
    }
    static int parse(String hex, int d) { try { return Color.parseColor(hex); } catch (Exception e) { return d; } }

    private View row(final JSONObject x, final int color) {
        final Context c = getContext();
        final LinearLayout r = UI.row(c); r.setGravity(Gravity.CENTER_VERTICAL);
        final Circle box = new Circle(c, color); r.addView(box, UI.lp(60, 60));
        LinearLayout txt = UI.col(c);
        TextView tt = UI.text(c, 21, Theme.regular(), Theme.TEXT); tt.setText(x.optString("title")); txt.addView(tt);
        String due = x.optString("due", "");
        if (!due.isEmpty() && !"null".equals(due)) {
            long ms = UI.parse(due);
            TextView d = UI.text(c, 15, Theme.regular(), x.optBoolean("overdue") ? RED : MUTED);
            d.setText(new java.text.SimpleDateFormat(x.optBoolean("dueToday") ? "'Today,' h:mm a" : "EEE, MMM d", Locale.US).format(new Date(ms)));
            txt.addView(d, UI.lp(-2, -2, 3));
        }
        LinearLayout.LayoutParams tl = UI.lpl(0, -2, 6); tl.weight = 1; r.addView(txt, tl);
        final TextView del = UI.text(c, 17, Theme.semibold(), Theme.TEXT); del.setText("Delete"); del.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(); g.setColor(RED); g.setCornerRadius(12); del.setBackground(g);
        del.setVisibility(GONE); r.addView(del, UI.lpl(110, 52, 12));
        final String id = x.optString("id");
        Motion.pressable(box, () -> {
            if (gone.contains(id) || id.isEmpty()) return;
            gone.add(id); box.tick();
            send("todoDone", id, x);
            r.animate().alpha(0f).setStartDelay(650).setDuration(Theme.T_BASE).withEndAction(() -> r.setVisibility(View.GONE)).start();
        });
        Motion.pressable(del, () -> {
            gone.add(id); send("todoDelete", id, x);
            r.animate().alpha(0f).translationX(-60).setDuration(Theme.T_BASE).withEndAction(() -> r.setVisibility(View.GONE)).start();
        });
        // Press and hold → Delete appears (a horizontal swipe still goes to the pager: that cancels the hold).
        r.setOnTouchListener(new View.OnTouchListener() {
            final Runnable hold = () -> { disarm(); del.setVisibility(VISIBLE); del.setAlpha(0f); del.animate().alpha(1f).setDuration(Theme.T_FAST).start(); armed = del; r.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); };
            float dx, dy;
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN: dx = e.getX(); dy = e.getY(); if (armed != null) disarm(); r.postDelayed(hold, 550); return true;
                    case MotionEvent.ACTION_MOVE: if (Math.abs(e.getX() - dx) > 20 || Math.abs(e.getY() - dy) > 20) r.removeCallbacks(hold); return true;
                    default: r.removeCallbacks(hold); return true;
                }
            }
        });
        return r;
    }
    private void disarm() { if (armed != null) { final View a = armed; a.animate().alpha(0f).setDuration(Theme.T_FAST).withEndAction(() -> a.setVisibility(GONE)).start(); armed = null; } }
    /** Title and list travel with every change: the iPhone (Mac asleep) can only find reminders by title. */
    private void send(String type, String id, JSONObject x) { try { act.command(new JSONObject().put("type", type).put("id", id).put("title", x.optString("title")).put("list", x.optString("list"))); } catch (JSONException ignored) {} }

    /** iOS "⊕ New Reminder": tap to type (the frame's keyboard), Done saves it to Apple Reminders. */
    private View newRow() {
        final Context c = getContext();
        final LinearLayout r = UI.row(c); r.setGravity(Gravity.CENTER_VERTICAL);
        IconView plus = new IconView(c, "plus", 20).circle(defaultColor).color(0xFF000000); r.addView(plus, UI.lpl(32, 32, 14));
        final TextView label = UI.text(c, 21, Theme.medium(), defaultColor); label.setText("New Reminder"); r.addView(label, UI.lpl(-2, -2, 22));
        final EditText input = new EditText(c);
        input.setTextColor(Theme.TEXT); input.setHintTextColor(MUTED); input.setHint("New Reminder"); input.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, 21);
        input.setTypeface(Theme.regular()); input.setBackground(null); input.setSingleLine(true); input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        input.setVisibility(GONE);
        LinearLayout.LayoutParams il = UI.lpl(0, -2, 18); il.weight = 1; r.addView(input, il);
        Motion.pressable(r, () -> {
            label.setVisibility(GONE); input.setVisibility(VISIBLE); input.requestFocus();
            ((InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(input, InputMethodManager.SHOW_IMPLICIT);
        });
        input.setOnEditorActionListener((v, actionId, ev) -> {
            String text = input.getText().toString().trim();
            ((InputMethodManager) c.getSystemService(Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(input.getWindowToken(), 0);
            if (!text.isEmpty()) {
                try {
                    act.command(new JSONObject().put("type", "todoAdd").put("title", text).put("list", defaultList));
                    added.add(new JSONObject().put("id", "").put("title", text).put("list", defaultList).put("color", String.format("#%06X", defaultColor & 0xFFFFFF)));
                } catch (JSONException ignored) {}
            }
            input.setText(""); input.setVisibility(GONE); label.setVisibility(VISIBLE);
            if (!text.isEmpty()) forceRebind();
            return true;
        });
        return r;
    }
    private void forceRebind() { JSONObject last = lastFeed(); if (last != null) bind(last); }

    /** The Reminders circle: hollow in the list colour, fills with a check when tapped. */
    static class Circle extends View {
        final int color; float f; final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Circle(Context c, int color) { super(c); this.color = color; }
        void tick() { android.animation.ValueAnimator a = android.animation.ValueAnimator.ofFloat(0, 1); a.setDuration(Theme.T_BASE); a.setInterpolator(Theme.EASE); a.addUpdateListener(v -> { f = (float) v.getAnimatedValue(); invalidate(); }); a.start(); }
        @Override protected void onDraw(Canvas c) {
            float cx = getWidth() / 2f, cy = getHeight() / 2f, r = 13;
            p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2f); p.setColor(f > 0 ? color : 0xFF5A5A5E); c.drawCircle(cx, cy, r, p);
            if (f > 0) { p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawCircle(cx, cy, r * f, p); if (f > .5f) Icons.draw(c, "check", cx - 10, cy - 10, 20, Theme.alpha(0xFFFFFFFF, (f - .5f) * 2)); }
        }
    }
}
