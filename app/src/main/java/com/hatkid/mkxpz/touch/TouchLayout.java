package com.hatkid.mkxpz.touch;

import android.content.Context;
import android.view.KeyEvent;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;

/** A set of touch controls, saved per game as JSON (files/touch/<game id>.json). */
public class TouchLayout
{
    public final List<TouchControl> controls = new ArrayList<>();
    /** Touches outside the controls act as a mouse (left click, long press = right). */
    public boolean mouseMode;

    /** Keys offered by the editor's "Add button" list: label -> Android key code. */
    public static final Object[][] KEYS = {
        // Keyboard bindings differ per RGSS version (RGSS1: Z=A, C=C; RGSS2+
        // binds only Z=C). Space/Enter=C, X/Esc=B, Shift=A on every version.
        {"A (Z)", KeyEvent.KEYCODE_Z}, {"B (X)", KeyEvent.KEYCODE_X}, {"C (C)", KeyEvent.KEYCODE_C},
        {"X (A)", KeyEvent.KEYCODE_A}, {"Y (S)", KeyEvent.KEYCODE_S}, {"Z (D)", KeyEvent.KEYCODE_D},
        {"L (Q)", KeyEvent.KEYCODE_Q}, {"R (W)", KeyEvent.KEYCODE_W},
        {"Shift", KeyEvent.KEYCODE_SHIFT_LEFT}, {"Ctrl", KeyEvent.KEYCODE_CTRL_LEFT}, {"Alt", KeyEvent.KEYCODE_ALT_LEFT},
        {"Enter", KeyEvent.KEYCODE_ENTER}, {"Esc", KeyEvent.KEYCODE_ESCAPE}, {"Space", KeyEvent.KEYCODE_SPACE},
        {"Tab", KeyEvent.KEYCODE_TAB}, {"Backspace", KeyEvent.KEYCODE_DEL},
        {"↑", KeyEvent.KEYCODE_DPAD_UP}, {"↓", KeyEvent.KEYCODE_DPAD_DOWN},
        {"←", KeyEvent.KEYCODE_DPAD_LEFT}, {"→", KeyEvent.KEYCODE_DPAD_RIGHT},
        {"F1", KeyEvent.KEYCODE_F1}, {"F2", KeyEvent.KEYCODE_F2}, {"F3", KeyEvent.KEYCODE_F3},
        {"F4", KeyEvent.KEYCODE_F4}, {"F5", KeyEvent.KEYCODE_F5}, {"F6", KeyEvent.KEYCODE_F6},
        {"F7", KeyEvent.KEYCODE_F7}, {"F8", KeyEvent.KEYCODE_F8}, {"F9", KeyEvent.KEYCODE_F9},
        {"F10", KeyEvent.KEYCODE_F10}, {"F11", KeyEvent.KEYCODE_F11}, {"F12", KeyEvent.KEYCODE_F12},
        {"1", KeyEvent.KEYCODE_1}, {"2", KeyEvent.KEYCODE_2}, {"3", KeyEvent.KEYCODE_3},
        {"4", KeyEvent.KEYCODE_4}, {"5", KeyEvent.KEYCODE_5}, {"6", KeyEvent.KEYCODE_6},
        {"7", KeyEvent.KEYCODE_7}, {"8", KeyEvent.KEYCODE_8}, {"9", KeyEvent.KEYCODE_9},
        {"0", KeyEvent.KEYCODE_0},
        {"E", KeyEvent.KEYCODE_E}, {"F", KeyEvent.KEYCODE_F}, {"G", KeyEvent.KEYCODE_G},
        {"H", KeyEvent.KEYCODE_H}, {"I", KeyEvent.KEYCODE_I}, {"J", KeyEvent.KEYCODE_J},
        {"K", KeyEvent.KEYCODE_K}, {"L", KeyEvent.KEYCODE_L}, {"M", KeyEvent.KEYCODE_M},
        {"N", KeyEvent.KEYCODE_N}, {"O", KeyEvent.KEYCODE_O}, {"P", KeyEvent.KEYCODE_P},
        {"R", KeyEvent.KEYCODE_R}, {"T", KeyEvent.KEYCODE_T}, {"U", KeyEvent.KEYCODE_U},
        {"V", KeyEvent.KEYCODE_V}, {"Y", KeyEvent.KEYCODE_Y},
    };

    public static File fileFor(Context c, String gameId)
    {
        File dir = new File(c.getFilesDir(), "touch");
        if (!dir.isDirectory())
            dir.mkdirs();
        return new File(dir, gameId.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
    }

    public static TouchLayout load(Context c, String gameId, boolean oneshot)
    {
        File f = fileFor(c, gameId);
        if (f.isFile()) {
            try (InputStream in = new FileInputStream(f)) {
                byte[] b = new byte[(int) f.length()];
                int n = 0;
                while (n < b.length) {
                    int r = in.read(b, n, b.length - n);
                    if (r < 0) break;
                    n += r;
                }
                return fromJson(new JSONObject(new String(b, 0, n, "UTF-8")));
            } catch (Exception ignored) {}
        }
        return oneshot ? oneshotDefault() : genericDefault();
    }

    public void save(Context c, String gameId)
    {
        try (OutputStream out = new FileOutputStream(fileFor(c, gameId))) {
            out.write(toJson().toString(2).getBytes("UTF-8"));
        } catch (Exception ignored) {}
    }

    public JSONObject toJson() throws Exception
    {
        JSONObject o = new JSONObject();
        o.put("version", 1);
        o.put("mouseMode", mouseMode);
        JSONArray a = new JSONArray();
        for (TouchControl t : controls)
            a.put(t.toJson());
        o.put("controls", a);
        return o;
    }

    public static TouchLayout fromJson(JSONObject o)
    {
        TouchLayout l = new TouchLayout();
        l.mouseMode = o.optBoolean("mouseMode", false);
        JSONArray a = o.optJSONArray("controls");
        if (a != null)
            for (int i = 0; i < a.length(); i++) {
                JSONObject c = a.optJSONObject(i);
                if (c != null)
                    l.controls.add(TouchControl.fromJson(c));
            }
        return l;
    }

    private static TouchControl b(int key, String label, float x, float y)
    {
        return new TouchControl(TouchControl.BUTTON, key, label, x, y, 54);
    }

    /**
     * Standard RPG Maker layout: D-pad + A B C X Y Z L R + modifiers.
     * OK and A map to Space and Shift: RGSS2+ has no letter-C binding
     * (only RGSS1 binds C to Input::C), while Space/Enter and Shift mean
     * Input::C and Input::A on every RGSS version.
     */
    public static TouchLayout genericDefault()
    {
        TouchLayout l = new TouchLayout();
        l.controls.add(new TouchControl(TouchControl.DPAD, 0, "", 0.13f, 0.68f, 150));
        l.controls.add(b(KeyEvent.KEYCODE_SPACE, "C", 0.93f, 0.62f));
        l.controls.add(b(KeyEvent.KEYCODE_X, "B", 0.85f, 0.76f));
        l.controls.add(b(KeyEvent.KEYCODE_SHIFT_LEFT, "A", 0.77f, 0.88f));
        l.controls.add(b(KeyEvent.KEYCODE_A, "X", 0.85f, 0.48f));
        l.controls.add(b(KeyEvent.KEYCODE_S, "Y", 0.93f, 0.36f));
        l.controls.add(b(KeyEvent.KEYCODE_D, "Z", 0.77f, 0.62f));
        l.controls.add(b(KeyEvent.KEYCODE_Q, "L", 0.06f, 0.12f));
        l.controls.add(b(KeyEvent.KEYCODE_W, "R", 0.94f, 0.12f));
        l.controls.add(b(KeyEvent.KEYCODE_SHIFT_LEFT, "SHIFT", 0.06f, 0.30f));
        l.controls.add(b(KeyEvent.KEYCODE_CTRL_LEFT, "CTRL", 0.06f, 0.44f));
        l.controls.add(b(KeyEvent.KEYCODE_ALT_LEFT, "ALT", 0.14f, 0.30f));
        return l;
    }

    /** OneShot: every key the PC version uses. */
    public static TouchLayout oneshotDefault()
    {
        TouchLayout l = new TouchLayout();
        l.controls.add(new TouchControl(TouchControl.DPAD, 0, "", 0.13f, 0.68f, 150));
        l.controls.add(b(KeyEvent.KEYCODE_C, "OK", 0.93f, 0.62f));        // ACTION
        l.controls.add(b(KeyEvent.KEYCODE_X, "BACK", 0.85f, 0.76f));      // CANCEL
        TouchControl run = b(KeyEvent.KEYCODE_Z, "RUN", 0.77f, 0.88f);    // RUN (hold)
        run.toggle = true;
        l.controls.add(run);
        l.controls.add(b(KeyEvent.KEYCODE_A, "MENU", 0.85f, 0.48f));      // MENU
        l.controls.add(b(KeyEvent.KEYCODE_S, "ITEMS", 0.93f, 0.36f));     // ITEMS
        l.controls.add(b(KeyEvent.KEYCODE_D, "DESEL", 0.77f, 0.62f));     // DEACTIVATE item
        l.controls.add(b(KeyEvent.KEYCODE_W, "FAST", 0.94f, 0.12f));      // fast text (R)
        l.controls.add(b(KeyEvent.KEYCODE_F1, "KEYS", 0.06f, 0.12f));     // F1: configure controls
        return l;
    }
}
