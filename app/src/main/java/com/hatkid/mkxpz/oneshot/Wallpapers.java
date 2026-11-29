package com.hatkid.mkxpz.oneshot;

import android.app.Activity;
import android.app.WallpaperManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.DisplayMetrics;
import android.widget.Toast;

import com.hatkid.mkxpz.AppPaths;
import com.hatkid.mkxpz.Prefs;
import com.hatkid.mkxpz.R;
import com.hatkid.mkxpz.ui.Ui;

import java.io.File;
import java.io.FileOutputStream;

/**
 * OneShot changes the PC desktop wallpaper as part of some puzzles.
 * On Android the player chooses (once) whether the game may change the real
 * device wallpaper, or only the in-app "Desktop" view (hamburger menu).
 * The current wallpaper is backed up when possible and restored on reset.
 */
public final class Wallpapers
{
    private static final String STATE = "wallpaper_state";
    private static final String BACKUP = "wallpaper_backup.png";

    private Wallpapers() {}

    private static File stateFile(Context c) { return new File(AppPaths.runtime(c), STATE); }
    private static File backupFile(Context c) { return new File(AppPaths.runtime(c), BACKUP); }

    /** Called on the UI thread. */
    public static void set(Activity a, String imagePath, int color)
    {
        saveState(a, imagePath, color);
        // Keep a copy in the virtual Desktop folder, like a real desktop
        copyToDesktop(a, imagePath);

        String mode = Prefs.wallpaperMode(a);
        if (Prefs.WALLPAPER_ASK.equals(mode)) {
            Ui.dialog(a).setTitle(R.string.wallpaper_title)
                .setMessage(R.string.wallpaper_question)
                .setCancelable(false)
                .setPositiveButton(R.string.wallpaper_allow, (d, w) -> {
                    Prefs.setWallpaperMode(a, Prefs.WALLPAPER_REAL);
                    applyReal(a, imagePath, color);
                })
                .setNegativeButton(R.string.wallpaper_only_app, (d, w) -> {
                    Prefs.setWallpaperMode(a, Prefs.WALLPAPER_VIRTUAL);
                    Toast.makeText(a, R.string.wallpaper_virtual_toast, Toast.LENGTH_LONG).show();
                })
                .show();
        } else if (Prefs.WALLPAPER_REAL.equals(mode)) {
            applyReal(a, imagePath, color);
        } else {
            Toast.makeText(a, R.string.wallpaper_virtual_toast, Toast.LENGTH_LONG).show();
        }
    }

    public static void reset(Activity a)
    {
        boolean applied = Prefs.get(a).getBoolean("wallpaper_applied", false);
        //noinspection ResultOfMethodCallIgnored
        stateFile(a).delete();
        if (!applied)
            return;
        Prefs.get(a).edit().putBoolean("wallpaper_applied", false).apply();
        new Thread(() -> {
            WallpaperManager wm = WallpaperManager.getInstance(a);
            try {
                File b = backupFile(a);
                Bitmap bmp = b.isFile() ? BitmapFactory.decodeFile(b.getAbsolutePath()) : null;
                if (bmp != null)
                    wm.setBitmap(bmp);
                else
                    wm.clear();
                //noinspection ResultOfMethodCallIgnored
                b.delete();
            } catch (Exception ignored) {}
        }, "mkxpz-wallpaper").start();
    }

    private static void applyReal(Activity a, String imagePath, int color)
    {
        final DisplayMetrics dm = a.getResources().getDisplayMetrics();
        new Thread(() -> {
            WallpaperManager wm = WallpaperManager.getInstance(a);
            try {
                if (!Prefs.get(a).getBoolean("wallpaper_applied", false))
                    backupCurrent(a, wm);
                int w = Math.max(dm.widthPixels, dm.heightPixels);
                int h = Math.min(dm.widthPixels, dm.heightPixels);
                // portrait phones use a portrait wallpaper
                Bitmap bmp = compose(imagePath, color, h, w);
                if (bmp == null)
                    return;
                wm.setBitmap(bmp);
                Prefs.get(a).edit().putBoolean("wallpaper_applied", true).apply();
            } catch (Exception e) {
                a.runOnUiThread(() -> Toast.makeText(a, R.string.wallpaper_failed, Toast.LENGTH_LONG).show());
            }
        }, "mkxpz-wallpaper").start();
    }

    private static void backupCurrent(Context c, WallpaperManager wm)
    {
        try {
            Drawable d = wm.getDrawable();
            Bitmap bmp;
            if (d instanceof BitmapDrawable) {
                bmp = ((BitmapDrawable) d).getBitmap();
            } else if (d != null && d.getIntrinsicWidth() > 0) {
                bmp = Bitmap.createBitmap(d.getIntrinsicWidth(), d.getIntrinsicHeight(), Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(bmp);
                d.setBounds(0, 0, cv.getWidth(), cv.getHeight());
                d.draw(cv);
            } else {
                return;
            }
            try (FileOutputStream out = new FileOutputStream(backupFile(c))) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
        } catch (Throwable ignored) {
            // No permission to read the wallpaper (Android 8.1+): reset will
            // restore the system default wallpaper instead.
        }
    }

    private static void saveState(Context c, String path, int color)
    {
        try (FileOutputStream out = new FileOutputStream(stateFile(c))) {
            out.write((path + "\n" + color).getBytes("UTF-8"));
        } catch (Exception ignored) {}
    }

    private static void copyToDesktop(Context c, String path)
    {
        try {
            File src = new File(path);
            if (!src.isFile())
                return;
            File dst = new File(AppPaths.desktop(c), "wallpaper" + path.substring(path.lastIndexOf('.')));
            try (java.io.InputStream in = new java.io.FileInputStream(src);
                 FileOutputStream out = new FileOutputStream(dst)) {
                byte[] buf = new byte[65536];
                int r;
                while ((r = in.read(buf)) > 0)
                    out.write(buf, 0, r);
            }
        } catch (Exception ignored) {}
    }

    /** Current OneShot desktop for the in-app Desktop view (or null). */
    public static Bitmap composeCurrent(Context c, int w, int h)
    {
        try {
            byte[] raw;
            File f = stateFile(c);
            if (!f.isFile())
                return compose(null, 0x3A6EA5, w, h); // classic blue desktop
            try (java.io.FileInputStream in = new java.io.FileInputStream(f)) {
                raw = new byte[(int) f.length()];
                int off = 0, r;
                while (off < raw.length && (r = in.read(raw, off, raw.length - off)) > 0)
                    off += r;
            }
            String[] p = new String(raw, "UTF-8").split("\n");
            int color = p.length > 1 ? Integer.parseInt(p[1].trim()) : 0;
            return compose(p[0], color, w, h);
        } catch (Exception e) {
            return null;
        }
    }

    /** Windows-style "centered" wallpaper: solid color + image in the middle. */
    static Bitmap compose(String imagePath, int color, int w, int h)
    {
        if (w <= 0 || h <= 0)
            return null;
        Bitmap out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(out);
        cv.drawColor(Color.rgb((color >> 16) & 0xff, (color >> 8) & 0xff, color & 0xff));
        if (imagePath != null) {
            Bitmap img = BitmapFactory.decodeFile(imagePath);
            if (img != null) {
                float scale = Math.min(w * 0.9f / img.getWidth(), h * 0.9f / img.getHeight());
                scale = Math.min(scale, Math.max(1f, Math.min(w, h) / 480f));
                int iw = (int) (img.getWidth() * scale), ih = (int) (img.getHeight() * scale);
                Rect dst = new Rect((w - iw) / 2, (h - ih) / 2, (w + iw) / 2, (h + ih) / 2);
                Paint paint = new Paint();
                paint.setFilterBitmap(false); // keep the pixel art crisp
                cv.drawBitmap(img, null, dst, paint);
            }
        }
        return out;
    }
}
