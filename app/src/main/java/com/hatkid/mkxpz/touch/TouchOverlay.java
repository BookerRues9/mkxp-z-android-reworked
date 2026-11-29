package com.hatkid.mkxpz.touch;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.util.SparseArray;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import com.hatkid.mkxpz.R;
import com.hatkid.mkxpz.ui.Ui;

import org.libsdl.app.SDLActivity;

/**
 * On-screen controls drawn from a {@link TouchLayout}. Play mode sends keys (and
 * mouse events in mouse mode) to the game; edit mode lets the player move,
 * resize, fade, add and remove controls.
 */
public class TouchOverlay extends FrameLayout
{
    public interface Listener
    {
        void onLayoutSaved(TouchLayout layout);
        void onEditorClosed();
    }

    private final Context ctx;
    private final String gameId;
    private final boolean oneshot;
    private TouchLayout layout;
    private Listener listener;

    /** Global multipliers from the launcher settings. */
    private float globalOpacity = 0.3f;
    private float globalScale = 1f;
    private boolean diagonal;

    private boolean editing;
    private boolean autoHidden;
    private TouchControl selected;
    private LinearLayout toolbar;
    private SeekBar sizeBar;
    private SeekBar alphaBar;
    private TextView selLabel;

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textP = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();

    // pointer id -> what it is holding
    private final SparseArray<TouchControl> held = new SparseArray<>();
    private final SparseArray<int[]> dpadKeys = new SparseArray<>();
    private int mousePointer = -1;
    private boolean mouseRight;
    private float dragDx, dragDy;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable longPress;

    public TouchOverlay(Context c, String gameId, boolean oneshot)
    {
        super(c);
        ctx = c;
        this.gameId = gameId;
        this.oneshot = oneshot;
        setWillNotDraw(false);
        layout = TouchLayout.load(c, gameId, oneshot);
        stroke.setStyle(Paint.Style.STROKE);
        textP.setTextAlign(Paint.Align.CENTER);
        textP.setFakeBoldText(true);
    }

    public void setListener(Listener l) { listener = l; }

    public void setGlobal(int opacityPct, int scalePct, boolean diagonal)
    {
        globalOpacity = Math.max(5, opacityPct) / 100f;
        globalScale = Math.max(30, scalePct) / 100f;
        this.diagonal = diagonal;
        invalidate();
    }

    public TouchLayout getLayout() { return layout; }

    public boolean isMouseMode() { return layout.mouseMode; }

    public void setMouseMode(boolean on)
    {
        layout.mouseMode = on;
        layout.save(ctx, gameId);
        invalidate();
    }

    /** Hidden while a physical controller / keyboard is used. */
    public void setAutoHidden(boolean hidden)
    {
        if (autoHidden == hidden)
            return;
        autoHidden = hidden;
        if (hidden)
            releaseAll();
        invalidate();
    }

    public boolean isAutoHidden() { return autoHidden; }

    // ------------------------------------------------------------ geometry

    private float px(TouchControl c) { return c.x * getWidth(); }
    private float py(TouchControl c) { return c.y * getHeight(); }
    private float radius(TouchControl c) { return Ui.dp(ctx, c.size) * (editing ? 1f : globalScale) / 2f; }

    private TouchControl hit(float x, float y)
    {
        TouchControl best = null;
        float bestD = Float.MAX_VALUE;
        for (TouchControl c : layout.controls) {
            float r = radius(c) * 1.15f;
            float dx = x - px(c), dy = y - py(c);
            float d = dx * dx + dy * dy;
            if (d <= r * r && d < bestD) {
                best = c;
                bestD = d;
            }
        }
        return best;
    }

    // -------------------------------------------------------------- drawing

    @Override
    protected void onDraw(Canvas canvas)
    {
        super.onDraw(canvas);
        if (autoHidden && !editing)
            return;
        if (getVisibility() != VISIBLE)
            return;
        for (TouchControl c : layout.controls)
            drawControl(canvas, c);
        if (layout.mouseMode && !editing) {
            textP.setTextSize(Ui.dp(ctx, 11));
            textP.setColor(0x99FFFFFF);
            canvas.drawText("🖱", getWidth() / 2f, Ui.dp(ctx, 62), textP);
        }
    }

    private void drawControl(Canvas cv, TouchControl c)
    {
        float cx = px(c), cy = py(c), r = radius(c);
        float a = editing ? Math.max(0.35f, c.opacity / 100f) : globalOpacity * c.opacity / 100f;
        boolean on = c.pressed || c.latched;
        int alpha = (int) (255 * Math.min(1f, a * (on ? 1.8f : 1f)));
        fill.setColor(on ? Color.WHITE : 0xFF202020);
        fill.setAlpha(on ? alpha / 2 : alpha);
        stroke.setColor(c == selected ? 0xFFF5C542 : Color.WHITE);
        stroke.setAlpha(c == selected ? 255 : alpha);
        stroke.setStrokeWidth(Ui.dp(ctx, c == selected ? 3 : 1.5f));
        textP.setColor(Color.WHITE);
        textP.setAlpha(Math.min(255, alpha + 60));

        if (TouchControl.DPAD.equals(c.type)) {
            float w = r * 0.36f;
            // cross
            rect.set(cx - w, cy - r, cx + w, cy + r);
            cv.drawRoundRect(rect, w * 0.4f, w * 0.4f, fill);
            cv.drawRoundRect(rect, w * 0.4f, w * 0.4f, stroke);
            rect.set(cx - r, cy - w, cx + r, cy + w);
            cv.drawRoundRect(rect, w * 0.4f, w * 0.4f, fill);
            cv.drawRoundRect(rect, w * 0.4f, w * 0.4f, stroke);
            textP.setTextSize(w * 0.9f);
            float o = r * 0.72f;
            cv.drawText("▲", cx, cy - o + w * 0.3f, textP);
            cv.drawText("▼", cx, cy + o + w * 0.3f, textP);
            cv.drawText("◀", cx - o, cy + w * 0.3f, textP);
            cv.drawText("▶", cx + o, cy + w * 0.3f, textP);
            return;
        }
        if (TouchControl.MOUSE.equals(c.type) && layout.mouseMode)
            fill.setColor(0xFFF5C542);
        cv.drawCircle(cx, cy, r, fill);
        cv.drawCircle(cx, cy, r, stroke);
        String t = TouchControl.MOUSE.equals(c.type) ? "🖱" : c.label;
        float ts = r * (t.length() <= 2 ? 0.8f : t.length() <= 4 ? 0.5f : 0.38f);
        textP.setTextSize(ts);
        cv.drawText(t, cx, cy + ts * 0.35f, textP);
        if (c.toggle) {
            textP.setTextSize(r * 0.28f);
            cv.drawText(c.latched ? "●" : "○", cx, cy + r * 0.75f, textP);
        }
    }

    // ---------------------------------------------------------------- input

    private void keyDown(int code) { SDLActivity.onNativeKeyDown(code); }
    private void keyUp(int code) { SDLActivity.onNativeKeyUp(code); }

    private void press(TouchControl c, int pointerId, float x, float y)
    {
        held.put(pointerId, c);
        if (TouchControl.DPAD.equals(c.type)) {
            updateDpad(c, pointerId, x, y);
            return;
        }
        if (TouchControl.MOUSE.equals(c.type)) {
            c.pressed = true;
            setMouseMode(!layout.mouseMode);
            return;
        }
        c.pressed = true;
        if (c.toggle) {
            c.latched = !c.latched;
            if (c.latched) keyDown(c.key); else keyUp(c.key);
        } else {
            keyDown(c.key);
        }
        invalidate();
    }

    private void release(int pointerId)
    {
        TouchControl c = held.get(pointerId);
        held.remove(pointerId);
        if (c == null)
            return;
        if (TouchControl.DPAD.equals(c.type)) {
            int[] keys = dpadKeys.get(pointerId);
            if (keys != null)
                for (int k : keys)
                    keyUp(k);
            dpadKeys.remove(pointerId);
            c.pressed = false;
        } else {
            c.pressed = false;
            if (!c.toggle && !TouchControl.MOUSE.equals(c.type))
                keyUp(c.key);
        }
        invalidate();
    }

    private void updateDpad(TouchControl c, int pointerId, float x, float y)
    {
        float dx = x - px(c), dy = y - py(c);
        float dead = radius(c) * 0.2f;
        java.util.ArrayList<Integer> want = new java.util.ArrayList<>();
        if (Math.hypot(dx, dy) > dead) {
            double ang = Math.toDegrees(Math.atan2(dy, dx)); // 0 = right, 90 = down
            if (diagonal) {
                if (ang > -67.5 && ang < 67.5) want.add(KeyEvent.KEYCODE_DPAD_RIGHT);
                if (ang > 112.5 || ang < -112.5) want.add(KeyEvent.KEYCODE_DPAD_LEFT);
                if (ang > 22.5 && ang < 157.5) want.add(KeyEvent.KEYCODE_DPAD_DOWN);
                if (ang < -22.5 && ang > -157.5) want.add(KeyEvent.KEYCODE_DPAD_UP);
            } else {
                if (ang >= -45 && ang < 45) want.add(KeyEvent.KEYCODE_DPAD_RIGHT);
                else if (ang >= 45 && ang < 135) want.add(KeyEvent.KEYCODE_DPAD_DOWN);
                else if (ang >= -135 && ang < -45) want.add(KeyEvent.KEYCODE_DPAD_UP);
                else want.add(KeyEvent.KEYCODE_DPAD_LEFT);
            }
        }
        int[] old = dpadKeys.get(pointerId, new int[0]);
        for (int k : old)
            if (!want.contains(k))
                keyUp(k);
        int[] now = new int[want.size()];
        for (int i = 0; i < now.length; i++) {
            now[i] = want.get(i);
            boolean had = false;
            for (int k : old) had |= k == now[i];
            if (!had)
                keyDown(now[i]);
        }
        dpadKeys.put(pointerId, now);
        boolean p = now.length > 0;
        if (p != c.pressed) {
            c.pressed = p;
            invalidate();
        }
    }

    private void releaseAll()
    {
        for (int i = held.size() - 1; i >= 0; i--)
            release(held.keyAt(i));
        for (TouchControl c : layout.controls)
            if (c.latched) {
                c.latched = false;
                keyUp(c.key);
            }
        if (mousePointer >= 0) {
            SDLActivity.onNativeMouse(mouseRight ? 2 : 1, MotionEvent.ACTION_UP, 0, 0, false);
            mousePointer = -1;
        }
    }

    private void mouse(int action, float x, float y)
    {
        // the SDL surface has the same size and position as this overlay
        int button = mouseRight ? 2 : 1;
        SDLActivity.onNativeMouse(action == MotionEvent.ACTION_MOVE ? 0 : button, action, x, y, false);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e)
    {
        if (getVisibility() != VISIBLE)
            return false;
        if (editing)
            return editTouch(e);
        if (autoHidden)
            return false;
        int action = e.getActionMasked();
        int idx = e.getActionIndex();
        int pid = e.getPointerId(idx);
        switch (action) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                float x = e.getX(idx), y = e.getY(idx);
                TouchControl c = hit(x, y);
                if (c != null) {
                    press(c, pid, x, y);
                    return true;
                }
                if (layout.mouseMode && mousePointer < 0) {
                    mousePointer = pid;
                    mouseRight = false;
                    mouse(MotionEvent.ACTION_MOVE, x, y);
                    mouse(MotionEvent.ACTION_DOWN, x, y);
                    final float fx = x, fy = y;
                    longPress = () -> {
                        // long press: turn it into a right click
                        mouse(MotionEvent.ACTION_UP, fx, fy);
                        mouseRight = true;
                        mouse(MotionEvent.ACTION_DOWN, fx, fy);
                    };
                    handler.postDelayed(longPress, 550);
                    return true;
                }
                // first finger outside the controls: let the game get it
                return action == MotionEvent.ACTION_POINTER_DOWN;
            }
            case MotionEvent.ACTION_MOVE:
                for (int i = 0; i < e.getPointerCount(); i++) {
                    int id = e.getPointerId(i);
                    float x = e.getX(i), y = e.getY(i);
                    if (id == mousePointer) {
                        if (longPress != null)
                            handler.removeCallbacks(longPress);
                        mouse(MotionEvent.ACTION_MOVE, x, y);
                        continue;
                    }
                    TouchControl c = held.get(id);
                    if (c == null)
                        continue;
                    if (TouchControl.DPAD.equals(c.type)) {
                        updateDpad(c, id, x, y);
                    } else if (!c.toggle && !TouchControl.MOUSE.equals(c.type)) {
                        // slide from one button to another
                        TouchControl n = hit(x, y);
                        if (n != null && n != c && TouchControl.BUTTON.equals(n.type) && !n.toggle) {
                            release(id);
                            press(n, id, x, y);
                        }
                    }
                }
                return true;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP:
            case MotionEvent.ACTION_CANCEL:
                if (action == MotionEvent.ACTION_CANCEL) {
                    releaseAll();
                    return true;
                }
                if (pid == mousePointer) {
                    if (longPress != null)
                        handler.removeCallbacks(longPress);
                    mouse(MotionEvent.ACTION_UP, e.getX(idx), e.getY(idx));
                    mousePointer = -1;
                    mouseRight = false;
                } else {
                    release(pid);
                }
                return true;
        }
        return true;
    }

    // --------------------------------------------------------------- editor

    public boolean isEditing() { return editing; }

    public void startEditor()
    {
        if (editing)
            return;
        releaseAll();
        editing = true;
        setVisibility(VISIBLE);
        buildToolbar();
        select(null);
        invalidate();
    }

    public void stopEditor(boolean save)
    {
        if (!editing)
            return;
        editing = false;
        if (save) {
            layout.save(ctx, gameId);
            if (listener != null)
                listener.onLayoutSaved(layout);
        } else {
            layout = TouchLayout.load(ctx, gameId, oneshot);
        }
        if (toolbar != null) {
            removeView(toolbar);
            toolbar = null;
        }
        selected = null;
        invalidate();
        if (listener != null)
            listener.onEditorClosed();
    }

    private Button tb(String text, View.OnClickListener l)
    {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(Color.WHITE);
        b.setBackground(Ui.rounded(0xCC333333, Ui.dp(ctx, 6)));
        b.setPadding(Ui.dp(ctx, 8), 0, Ui.dp(ctx, 8), 0);
        b.setMinHeight(0);
        b.setMinimumHeight(Ui.dp(ctx, 34));
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Ui.dp(ctx, 34));
        lp.setMargins(Ui.dp(ctx, 3), 0, Ui.dp(ctx, 3), 0);
        b.setLayoutParams(lp);
        return b;
    }

    private void buildToolbar()
    {
        toolbar = new LinearLayout(ctx);
        toolbar.setOrientation(LinearLayout.VERTICAL);
        toolbar.setBackgroundColor(0xE0101010);
        int p = Ui.dp(ctx, 6);
        toolbar.setPadding(p, p, p, p);

        LinearLayout row1 = new LinearLayout(ctx);
        row1.setGravity(Gravity.CENTER_VERTICAL);
        row1.addView(tb(ctx.getString(R.string.touch_add), v -> addDialog()));
        row1.addView(tb(ctx.getString(R.string.touch_edit_button), v -> { if (selected != null) editDialog(selected); }));
        row1.addView(tb(ctx.getString(R.string.touch_delete), v -> {
            if (selected != null) {
                layout.controls.remove(selected);
                select(null);
            }
        }));
        CheckBox mouse = new CheckBox(ctx);
        mouse.setText(R.string.touch_mouse_mode);
        mouse.setTextColor(Color.WHITE);
        mouse.setChecked(layout.mouseMode);
        mouse.setOnCheckedChangeListener((b, on) -> layout.mouseMode = on);
        row1.addView(mouse);
        row1.addView(tb(ctx.getString(R.string.touch_reset), v -> {
            layout = oneshot ? TouchLayout.oneshotDefault() : TouchLayout.genericDefault();
            select(null);
        }));
        row1.addView(tb(ctx.getString(R.string.cancel), v -> stopEditor(false)));
        row1.addView(tb(ctx.getString(R.string.touch_done), v -> stopEditor(true)));
        toolbar.addView(row1);

        LinearLayout row2 = new LinearLayout(ctx);
        row2.setGravity(Gravity.CENTER_VERTICAL);
        selLabel = Ui.text(ctx, "", 12, Color.WHITE);
        selLabel.setPadding(Ui.dp(ctx, 4), 0, Ui.dp(ctx, 8), 0);
        row2.addView(selLabel);
        row2.addView(Ui.text(ctx, ctx.getString(R.string.touch_size), 12, Color.LTGRAY));
        sizeBar = new SeekBar(ctx);
        sizeBar.setMax(260); // 30..290 dp
        sizeBar.setOnSeekBarChangeListener(new Seek(v -> { if (selected != null) { selected.size = 30 + v; invalidate(); } }));
        row2.addView(sizeBar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row2.addView(Ui.text(ctx, ctx.getString(R.string.touch_opacity), 12, Color.LTGRAY));
        alphaBar = new SeekBar(ctx);
        alphaBar.setMax(100);
        alphaBar.setOnSeekBarChangeListener(new Seek(v -> { if (selected != null) { selected.opacity = Math.max(5, v); invalidate(); } }));
        row2.addView(alphaBar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        toolbar.addView(row2);

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        addView(toolbar, lp);
    }

    private static class Seek implements SeekBar.OnSeekBarChangeListener
    {
        interface F { void set(int v); }
        private final F f;
        Seek(F f) { this.f = f; }
        @Override public void onProgressChanged(SeekBar s, int v, boolean user) { if (user) f.set(v); }
        @Override public void onStartTrackingTouch(SeekBar s) {}
        @Override public void onStopTrackingTouch(SeekBar s) {}
    }

    private void select(TouchControl c)
    {
        selected = c;
        if (selLabel != null) {
            selLabel.setText(c == null ? ctx.getString(R.string.touch_hint)
                : (TouchControl.DPAD.equals(c.type) ? "D-pad" : TouchControl.MOUSE.equals(c.type) ? "🖱" : c.label));
            sizeBar.setEnabled(c != null);
            alphaBar.setEnabled(c != null);
            if (c != null) {
                sizeBar.setProgress((int) c.size - 30);
                alphaBar.setProgress(c.opacity);
            }
        }
        invalidate();
    }

    private boolean editTouch(MotionEvent e)
    {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                TouchControl c = hit(x, y);
                select(c);
                if (c != null) {
                    dragDx = px(c) - x;
                    dragDy = py(c) - y;
                }
                return true;
            }
            case MotionEvent.ACTION_MOVE:
                if (selected != null && getWidth() > 0 && getHeight() > 0) {
                    selected.x = clamp((x + dragDx) / getWidth());
                    selected.y = clamp((y + dragDy) / getHeight());
                    invalidate();
                }
                return true;
        }
        return true;
    }

    private static float clamp(float v) { return Math.max(0.02f, Math.min(0.98f, v)); }

    private void addDialog()
    {
        String[] names = new String[TouchLayout.KEYS.length + 2];
        names[0] = "D-pad";
        names[1] = ctx.getString(R.string.touch_mouse_button);
        for (int i = 0; i < TouchLayout.KEYS.length; i++)
            names[i + 2] = (String) TouchLayout.KEYS[i][0];
        Ui.dialog(ctx).setTitle(R.string.touch_add).setItems(names, (d, which) -> {
            TouchControl c;
            if (which == 0)
                c = new TouchControl(TouchControl.DPAD, 0, "", 0.5f, 0.5f, 150);
            else if (which == 1)
                c = new TouchControl(TouchControl.MOUSE, 0, "", 0.5f, 0.5f, 50);
            else {
                Object[] k = TouchLayout.KEYS[which - 2];
                String label = ((String) k[0]).replaceAll(" \\(.*\\)", "");
                c = new TouchControl(TouchControl.BUTTON, (Integer) k[1], label, 0.5f, 0.5f, 54);
            }
            layout.controls.add(c);
            select(c);
            if (TouchControl.BUTTON.equals(c.type))
                editDialog(c);
        }).setNegativeButton(R.string.cancel, null).show();
    }

    /** Change the text and the hold-toggle of a button. */
    private void editDialog(TouchControl c)
    {
        if (!TouchControl.BUTTON.equals(c.type))
            return;
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(ctx, 18);
        box.setPadding(p, Ui.dp(ctx, 8), p, 0);
        EditText name = new EditText(ctx);
        name.setSingleLine(true);
        name.setText(c.label);
        box.addView(name);
        CheckBox toggle = new CheckBox(ctx);
        toggle.setText(R.string.touch_toggle);
        toggle.setChecked(c.toggle);
        box.addView(toggle);
        Ui.dialog(ctx).setTitle(R.string.touch_edit_button).setView(box)
            .setPositiveButton(android.R.string.ok, (d, w) -> {
                c.label = name.getText().toString().trim();
                c.toggle = toggle.isChecked();
                invalidate();
            })
            .setNegativeButton(R.string.cancel, null).show();
    }
}
