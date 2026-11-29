package com.hatkid.mkxpz.touch;

import org.json.JSONException;
import org.json.JSONObject;

/** One on-screen control: the D-pad, a key button or the mouse toggle. */
public class TouchControl
{
    public static final String DPAD = "dpad";
    public static final String BUTTON = "button";
    public static final String MOUSE = "mouse";

    public String type = BUTTON;
    /** Android key code sent to the game (BUTTON only). */
    public int key;
    public String label = "";
    /** Centre, as a fraction of the screen width / height. */
    public float x;
    public float y;
    /** Diameter in dp. */
    public float size = 56;
    /** 0..100 */
    public int opacity = 100;
    /** Tap once to hold the key down, tap again to release (e.g. RUN). */
    public boolean toggle;

    // runtime state
    transient boolean pressed;
    transient boolean latched;

    public TouchControl() {}

    public TouchControl(String type, int key, String label, float x, float y, float size)
    {
        this.type = type;
        this.key = key;
        this.label = label;
        this.x = x;
        this.y = y;
        this.size = size;
    }

    public JSONObject toJson() throws JSONException
    {
        JSONObject o = new JSONObject();
        o.put("type", type);
        o.put("key", key);
        o.put("label", label);
        o.put("x", (double) x);
        o.put("y", (double) y);
        o.put("size", (double) size);
        o.put("opacity", opacity);
        o.put("toggle", toggle);
        return o;
    }

    public static TouchControl fromJson(JSONObject o)
    {
        TouchControl c = new TouchControl();
        c.type = o.optString("type", BUTTON);
        c.key = o.optInt("key", 0);
        c.label = o.optString("label", "");
        c.x = (float) o.optDouble("x", 0.5);
        c.y = (float) o.optDouble("y", 0.5);
        c.size = (float) o.optDouble("size", 56);
        c.opacity = o.optInt("opacity", 100);
        c.toggle = o.optBoolean("toggle", false);
        return c;
    }
}
