package com.hatkid.mkxpz.fs;

import android.webkit.MimeTypeMap;

import java.util.Locale;

public final class Mime
{
    private Mime() {}

    public static String extension(String name)
    {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public static String fromName(String name)
    {
        String ext = extension(name);
        switch (ext) {
            case "rxdata": case "rvdata": case "rvdata2":
            case "rgssad": case "rgss2a": case "rgss3a":
            case "dat": case "exe": case "dll":
                return "application/octet-stream";
            case "rb": case "ini": case "po": case "loc": case "log": case "cfg": case "conf":
            case "md": case "txt":
                return "text/plain";
            case "json":
                return "application/json";
            case "ogg":
                return "audio/ogg";
            case "bmp":
                return "image/bmp";
        }
        String m = ext.isEmpty() ? null : MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return m == null ? "application/octet-stream" : m;
    }

    public static boolean isImage(String name)
    {
        String e = extension(name);
        return e.equals("png") || e.equals("jpg") || e.equals("jpeg") || e.equals("bmp")
            || e.equals("gif") || e.equals("webp");
    }

    public static boolean isText(String name)
    {
        String m = fromName(name);
        return m.startsWith("text/") || m.equals("application/json") || m.equals("application/xml");
    }
}
