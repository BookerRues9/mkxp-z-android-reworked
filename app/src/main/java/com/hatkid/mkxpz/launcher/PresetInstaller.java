package com.hatkid.mkxpz.launcher;

import android.content.Context;
import android.content.res.AssetManager;
import android.util.Log;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Single-game preset: {@code assets/game.preset.json} (+ {@code assets/game/**})
 * is expanded into {@code filesDir/<targetDir>} on first start; the launcher
 * library stays hidden. Re-expands only when the shipped manifest changes.
 */
public final class PresetInstaller
{
    private static final String TAG = "mkxp-z[Preset]";
    public static final String CONFIG_ASSET = "game.preset.json";
    public static final String MANIFEST_ASSET = "game.manifest.sha256";

    private PresetInstaller() {}

    /** The preset config, or null when this APK ships no preset game. */
    public static JSONObject config(Context ctx)
    {
        try (InputStream in = ctx.getAssets().open(CONFIG_ASSET)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int r;
            while ((r = in.read(b)) > 0)
                buf.write(b, 0, r);
            return new JSONObject(buf.toString("UTF-8"));
        } catch (Exception e) {
            return null;
        }
    }

    public static File ensureInstalled(Context ctx, JSONObject cfg) throws IOException
    {
        String assetDir = cfg.optString("gameDir", "game");
        File base = ctx.getFilesDir();
        if (cfg.optBoolean("externalDir", false)) {
            File ext = ctx.getExternalFilesDir(null);
            if (ext != null)
                base = ext;
        }
        File dst = new File(base, cfg.optString("targetDir", "game"));
        File stamp = new File(ctx.getFilesDir(), "game.preset.sha256");
        String expected = readStringFromAssets(ctx.getAssets(), MANIFEST_ASSET);
        String current = stamp.isFile() ? readString(stamp) : "";
        if (!expected.isEmpty() && expected.equals(current) && dst.isDirectory()) {
            Log.i(TAG, "preset up to date: " + dst);
            return dst;
        }
        Log.i(TAG, "expanding " + assetDir + " -> " + dst);
        deleteRecursive(dst);
        copyAssets(ctx.getAssets(), assetDir, dst);
        writeString(stamp, expected.isEmpty() ? manifestOf(dst) : expected);
        return dst;
    }

    private static void copyAssets(AssetManager am, String path, File dst) throws IOException
    {
        String[] children = am.list(path);
        if (children != null && children.length > 0) {
            //noinspection ResultOfMethodCallIgnored
            dst.mkdirs();
            for (String child : children)
                copyAssets(am, path + "/" + child, new File(dst, child));
            return;
        }
        try (InputStream in = am.open(path); OutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[65536];
            int r;
            while ((r = in.read(buf)) > 0)
                out.write(buf, 0, r);
        }
    }

    private static String manifestOf(File dir) throws IOException
    {
        List<String> lines = new ArrayList<>();
        collect(dir, dir, lines);
        Collections.sort(lines);
        StringBuilder sb = new StringBuilder();
        for (String line : lines)
            sb.append(line).append('\n');
        return sb.toString();
    }

    private static void collect(File root, File dir, List<String> lines) throws IOException
    {
        File[] files = dir.listFiles();
        if (files == null)
            return;
        for (File f : files) {
            if (f.isDirectory()) {
                collect(root, f, lines);
            } else {
                String rel = root.toURI().relativize(f.toURI()).getPath();
                lines.add(sha256(f) + "  " + rel);
            }
        }
    }

    private static String sha256(File f) throws IOException
    {
        try (InputStream in = new FileInputStream(f)) {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[65536];
            int r;
            while ((r = in.read(buf)) > 0)
                md.update(buf, 0, r);
            StringBuilder sb = new StringBuilder();
            for (byte x : md.digest())
                sb.append(String.format("%02x", x));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IOException(e);
        }
    }

    private static String readStringFromAssets(AssetManager am, String path)
    {
        try (InputStream in = am.open(path)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int r;
            while ((r = in.read(b)) > 0)
                buf.write(b, 0, r);
            return buf.toString("UTF-8");
        } catch (Exception e) {
            return "";
        }
    }

    private static String readString(File f) throws IOException
    {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream buf = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int r;
            while ((r = in.read(b)) > 0)
                buf.write(b, 0, r);
            return buf.toString("UTF-8");
        }
    }

    private static void writeString(File f, String text) throws IOException
    {
        try (OutputStream out = new FileOutputStream(f)) {
            out.write(text.getBytes("UTF-8"));
        }
    }

    static void deleteRecursive(File f)
    {
        if (!f.exists())
            return;
        File[] children = f.listFiles();
        if (children != null)
            for (File c : children)
                deleteRecursive(c);
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
