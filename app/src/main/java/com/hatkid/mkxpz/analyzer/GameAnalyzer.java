package com.hatkid.mkxpz.analyzer;

import android.content.Context;

import com.hatkid.mkxpz.AppPaths;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.Inflater;

/**
 * Looks at a game folder and writes analysis_<id>.json: engine version, which
 * scripts file to start, PC-only features the scripts use and the
 * compatibility patches the launcher should load for them.
 *
 * A "mkxpz-compat.json" in the game folder overrides the result, e.g.
 * {"patches":["win32api"], "disablePatches":["oneshot"], "rgssVersion":1}
 */
public final class GameAnalyzer
{
    public static final int VERSION = 2;

    /** Feature id -> regex searched in the scripts. */
    private static final Map<String, Pattern> FEATURES = new LinkedHashMap<>();
    static {
        FEATURES.put("win32api", Pattern.compile("Win32API"));
        FEATURES.put("oneshot_modules", Pattern.compile("\\b(Oneshot|Journal|Wallpaper|Niko)\\.[a-z_]+"));
        FEATURES.put("steam", Pattern.compile("\\bSteam\\.(unlock|lock|enabled)"));
        FEATURES.put("registry", Pattern.compile("RegOpenKey|RegQueryValue|RegSetValue"));
        FEATURES.put("ini_read", Pattern.compile("GetPrivateProfileString"));
        FEATURES.put("key_state", Pattern.compile("GetAsyncKeyState|GetKeyState|GetKeyboardState"));
        FEATURES.put("window_api", Pattern.compile("FindWindow|GetActiveWindow|SetWindowPos|MoveWindow|GetWindowRect|ShowWindow"));
        FEATURES.put("message_box", Pattern.compile("MessageBox[AW]?"));
        FEATURES.put("mouse_api", Pattern.compile("GetCursorPos|ScreenToClient|ShowCursor|Mouse\\.(x|y|pos|press|trigger)"));
        FEATURES.put("mkxp_aware", Pattern.compile("\\bMKXP\\b|System\\.(platform|data_directory|user_name)"));
        FEATURES.put("resize_screen", Pattern.compile("Graphics\\.resize_screen\\s*\\(?\\s*(\\d+)\\s*,\\s*(\\d+)"));
        FEATURES.put("custom_resolution_dll", Pattern.compile("Display\\.dll|Resolution\\.dll|RGSSLinker"));
        FEATURES.put("external_dll", Pattern.compile("\\.dll['\"]"));
        FEATURES.put("require", Pattern.compile("^\\s*require\\s", Pattern.MULTILINE));
        FEATURES.put("font_default", Pattern.compile("Font\\.default_name\\s*=\\s*([^\\n]+)"));
        FEATURES.put("video", Pattern.compile("Graphics\\.play_movie|\\.ogv['\"]"));
        FEATURES.put("midi", Pattern.compile("\\.mid['\"]"));
    }

    private GameAnalyzer() {}

    public static File fileFor(Context c, String id)
    {
        return new File(AppPaths.runtime(c), "analysis_" + id.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
    }

    /** Uses the cached result unless the scripts file changed. */
    public static JSONObject loadOrAnalyze(Context c, File gameDir, String id, boolean force)
    {
        File f = fileFor(c, id);
        if (!force && f.isFile()) {
            try {
                JSONObject o = new JSONObject(readText(f));
                File src = new File(o.optString("_source", "-"));
                if (o.optInt("analyzerVersion") == VERSION && src.isFile()
                    && src.lastModified() == o.optLong("_sourceTime"))
                    return applyOverrides(gameDir, o);
            } catch (Exception ignored) {}
        }
        JSONObject o = analyze(gameDir);
        try (OutputStream out = new FileOutputStream(f)) {
            out.write(o.toString(2).getBytes("UTF-8"));
        } catch (Exception ignored) {}
        return applyOverrides(gameDir, o);
    }

    public static JSONObject analyze(File dir)
    {
        JSONObject r = new JSONObject();
        JSONArray warnings = new JSONArray();
        JSONArray patches = new JSONArray();
        try {
            r.put("analyzerVersion", VERSION);
            r.put("game", "generic");
            File ini = new File(dir, "Game.ini");
            String iniScripts = null, iniLib = null, title = null;
            if (ini.isFile()) {
                title = iniValue(ini, "Title");
                iniScripts = iniValue(ini, "Scripts");
                iniLib = iniValue(ini, "Library");
            }
            r.put("title", title == null ? dir.getName() : title);
            if (iniLib != null) r.put("library", iniLib);
            if (ini.isFile()) {
                String rtp = iniValue(ini, "RTP1");
                if (rtp == null || rtp.isEmpty()) rtp = iniValue(ini, "RTP");
                if (rtp != null && !rtp.isEmpty()) r.put("rtp", rtp);
            }

            // engine version
            int rgss = 0;
            String lib = iniLib == null ? "" : iniLib.toLowerCase(Locale.ROOT);
            if (lib.contains("rgss1") || lib.contains("rgss10")) rgss = 1;
            else if (lib.contains("rgss2")) rgss = 2;
            else if (lib.contains("rgss3")) rgss = 3;

            // archive
            File archive = null;
            for (String n : new String[] {"Game.rgss3a", "Game.rgss2a", "Game.rgssad"})
                if (new File(dir, n).isFile()) { archive = new File(dir, n); break; }
            if (archive != null) r.put("archive", archive.getName());

            // scripts file: Game.ini, then the usual names (OneShot uses xScripts)
            java.util.List<String> cl = new java.util.ArrayList<>();
            if (iniScripts != null && !iniScripts.isEmpty())
                cl.add(iniScripts.replace('\\', '/'));
            for (String c : new String[] {"Data/xScripts.rxdata", "Data/Scripts.rxdata", "Data/Scripts.rvdata", "Data/Scripts.rvdata2"})
                if (!cl.contains(c)) cl.add(c);
            String[] candidates = cl.toArray(new String[0]);
            String scripts = null;
            byte[] data = null;
            File source = null;
            for (String s : candidates) {
                File sf = new File(dir, s);
                if (sf.isFile()) {
                    scripts = s;
                    data = readBytes(sf);
                    source = sf;
                    break;
                }
            }
            if (data == null && archive != null) {
                RgssArchive a = RgssArchive.open(archive);
                for (String s : candidates) {
                    RgssArchive.Entry e = a.find(s);
                    if (e != null) {
                        scripts = s;
                        data = a.read(e);
                        source = archive;
                        break;
                    }
                }
                r.put("archiveFiles", a.entries.size());
            }
            if (!ini.isFile())
                r.put("iniStatus", "missing");
            else if (iniScripts == null || iniScripts.isEmpty() || scripts == null
                     || !iniScripts.replace('\\', '/').equalsIgnoreCase(scripts))
                r.put("iniStatus", "broken");
            else
                r.put("iniStatus", "ok");
            if (scripts == null) {
                warnings.put("No scripts file found (Game.ini Scripts=, Data/Scripts.*)");
            } else {
                r.put("scripts", scripts);
                if (rgss == 0)
                    rgss = scripts.endsWith(".rvdata2") ? 3 : scripts.endsWith(".rvdata") ? 2 : 1;
            }
            if (source != null) {
                r.put("_source", source.getAbsolutePath());
                r.put("_sourceTime", source.lastModified());
            }
            r.put("rgssVersion", rgss);
            r.put("engine", rgss == 1 ? "RPG Maker XP" : rgss == 2 ? "RPG Maker VX" : rgss == 3 ? "RPG Maker VX Ace" : "unknown");

            // scripts content
            JSONObject feats = new JSONObject();
            JSONObject where = new JSONObject();
            if (data != null) {
                List<?> list = (List<?>) RubyMarshal.load(data);
                r.put("scriptCount", list.size());
                Inflater inf = new Inflater();
                byte[] buf = new byte[65536];
                for (Object item : list) {
                    if (!(item instanceof List)) continue;
                    List<?> s = (List<?>) item;
                    if (s.size() < 3 || !(s.get(2) instanceof byte[])) continue;
                    String name = s.get(1) instanceof byte[] ? new String((byte[]) s.get(1), "UTF-8") : String.valueOf(s.get(1));
                    inf.reset();
                    inf.setInput((byte[]) s.get(2));
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    try {
                        while (!inf.finished()) {
                            int n = inf.inflate(buf);
                            if (n == 0 && (inf.needsInput() || inf.needsDictionary())) break;
                            out.write(buf, 0, n);
                        }
                    } catch (Exception ex) {
                        continue;
                    }
                    String code = out.toString("UTF-8");
                    for (Map.Entry<String, Pattern> fe : FEATURES.entrySet()) {
                        Matcher m = fe.getValue().matcher(code);
                        int count = 0;
                        while (m.find()) {
                            count++;
                            if (fe.getKey().equals("resize_screen") && !r.has("resolution"))
                                r.put("resolution", new JSONArray().put(Integer.parseInt(m.group(1))).put(Integer.parseInt(m.group(2))));
                            if (fe.getKey().equals("font_default") && !r.has("defaultFont"))
                                r.put("defaultFont", m.group(1).trim());
                        }
                        if (count > 0) {
                            feats.put(fe.getKey(), feats.optInt(fe.getKey()) + count);
                            JSONArray w = where.optJSONArray(fe.getKey());
                            if (w == null) where.put(fe.getKey(), w = new JSONArray());
                            if (w.length() < 8) w.put(name);
                        }
                    }
                }
                inf.end();
            }
            r.put("features", feats);
            r.put("featureScripts", where);

            // OneShot (Steam / itch)
            boolean oneshot = (feats.has("oneshot_modules") && "Data/xScripts.rxdata".equals(scripts))
                || (new File(dir, "oneshot.exe").isFile() && "Data/xScripts.rxdata".equals(scripts));
            if (oneshot) {
                r.put("game", "oneshot");
                patches.put("oneshot");
            } else if (feats.has("win32api") || feats.has("ini_read") || feats.has("key_state")) {
                patches.put("win32api");
            }
            if (feats.has("custom_resolution_dll"))
                warnings.put("Uses a resolution DLL; mkxp-z resizes with Graphics.resize_screen instead");
            if (feats.has("external_dll") && !oneshot)
                warnings.put("Calls Windows DLLs; those calls get safe dummy results on Android");
            if (feats.has("registry"))
                warnings.put("Reads the Windows registry; dummy values are returned");
            if (feats.has("require"))
                warnings.put("Loads external Ruby files with require");
            if (feats.has("video"))
                warnings.put("Plays videos (only Ogg Theora is supported)");
            r.put("patches", patches);
            r.put("warnings", warnings);
        } catch (Exception e) {
            try {
                warnings.put("Analysis error: " + e.getMessage());
                r.put("warnings", warnings);
                r.put("patches", patches);
            } catch (Exception ignored) {}
        }
        return r;
    }

    /**
     * Writes a Game.ini that mkxp-z (and scripts reading it) can use when the
     * game has none or its Scripts= entry is wrong. An existing file is kept
     * as Game.ini.orig. Returns the resulting status: ok, generated, fixed,
     * or readonly (the folder can't be written: the launcher passes the
     * values to mkxp-z directly instead).
     */
    public static String ensureIni(File dir, JSONObject a)
    {
        String status = a.optString("iniStatus", "ok");
        String scripts = a.optString("scripts", null);
        if (!"missing".equals(status) && !"broken".equals(status) || scripts == null)
            return status;
        int rgss = a.optInt("rgssVersion", 1);
        String lib = rgss == 3 ? "System\\RGSS301.dll" : rgss == 2 ? "RGSS202E.dll" : "RGSS102E.dll";
        String rtp = rgss == 3 ? "RTP=RPGVXAce" : rgss == 2 ? "RTP=RPGVX" : "RTP1=Standard\r\nRTP2=\r\nRTP3=";
        String scriptsWin = scripts.replace('/', '\\');
        File ini = new File(dir, "Game.ini");
        try {
            String text;
            if ("missing".equals(status)) {
                text = "[Game]\r\nLibrary=" + lib + "\r\nScripts=" + scriptsWin + "\r\nTitle="
                    + a.optString("title", dir.getName()) + "\r\n" + rtp + "\r\n";
            } else {
                // keep everything, only fix (or add) Scripts= in [Game]
                // byte-preserving: titles are often Shift-JIS / GBK
                String old = new String(readBytes(ini), "ISO-8859-1");
                File bak = new File(dir, "Game.ini.orig");
                if (!bak.exists()) {
                    try (OutputStream o = new FileOutputStream(bak)) { o.write(readBytes(ini)); }
                }
                StringBuilder sb = new StringBuilder();
                boolean inGame = false, done = false, sawGame = false;
                for (String line : old.split("\r?\n", -1)) {
                    String t = line.trim();
                    if (t.startsWith("[")) {
                        if (inGame && !done) { sb.append("Scripts=").append(scriptsWin).append("\r\n"); done = true; }
                        inGame = t.equalsIgnoreCase("[Game]");
                        sawGame |= inGame;
                    } else if (inGame && t.toLowerCase(Locale.ROOT).startsWith("scripts=")) {
                        if (!done) sb.append("Scripts=").append(scriptsWin).append("\r\n");
                        done = true;
                        continue;
                    }
                    if (!line.isEmpty() || sb.length() > 0)
                        sb.append(line).append("\r\n");
                }
                if (!sawGame)
                    sb.insert(0, "[Game]\r\nLibrary=" + lib + "\r\nScripts=" + scriptsWin + "\r\n");
                else if (!done)
                    sb.append("Scripts=").append(scriptsWin).append("\r\n");
                text = sb.toString();
            }
            try (OutputStream o = new FileOutputStream(ini)) {
                o.write(text.getBytes("missing".equals(status) ? "UTF-8" : "ISO-8859-1"));
            }
            String res = "missing".equals(status) ? "generated" : "fixed";
            a.put("iniStatus", res);
            return res;
        } catch (Exception e) {
            try { a.put("iniStatus", "readonly"); } catch (Exception ignored) {}
            return "readonly";
        }
    }

    /** Merges mkxpz-compat.json (game folder) on top of the analysis. */
    private static JSONObject applyOverrides(File dir, JSONObject o)
    {
        File f = new File(dir, "mkxpz-compat.json");
        if (!f.isFile())
            return o;
        try {
            JSONObject ov = new JSONObject(readText(f));
            JSONObject r = new JSONObject(o.toString());
            JSONArray patches = r.optJSONArray("patches");
            if (patches == null) patches = new JSONArray();
            JSONArray add = ov.optJSONArray("patches");
            if (add != null)
                for (int i = 0; i < add.length(); i++)
                    if (!contains(patches, add.optString(i))) patches.put(add.optString(i));
            JSONArray rem = ov.optJSONArray("disablePatches");
            JSONArray out = new JSONArray();
            for (int i = 0; i < patches.length(); i++)
                if (rem == null || !contains(rem, patches.optString(i))) out.put(patches.optString(i));
            r.put("patches", out);
            for (String k : new String[] {"rgssVersion", "scripts", "game", "title"})
                if (ov.has(k)) r.put(k, ov.get(k));
            r.put("overridden", true);
            return r;
        } catch (Exception e) {
            return o;
        }
    }

    public static boolean contains(JSONArray a, String v)
    {
        for (int i = 0; a != null && i < a.length(); i++)
            if (v.equals(a.optString(i))) return true;
        return false;
    }

    /** Short human summary for the launcher. */
    public static String summary(JSONObject o)
    {
        StringBuilder s = new StringBuilder();
        s.append(o.optString("engine", "?"));
        if (o.has("scripts")) s.append("\nScripts: ").append(o.optString("scripts"));
        if (o.has("archive")) s.append("\nArchive: ").append(o.optString("archive"));
        if (o.has("iniStatus")) s.append("\nGame.ini: ").append(o.optString("iniStatus"));
        if (o.has("rtp")) {
            int v = o.optInt("rgssVersion", 1);
            s.append("\nRTP: ").append(o.optString("rtp")).append(" → mkxp-z/RTP/")
             .append(v == 3 ? "RPGVXAce" : v == 2 ? "RPGVX" : "Standard");
        }
        if (o.has("scriptCount")) s.append(" (").append(o.optInt("scriptCount")).append(" scripts)");
        if (o.has("resolution")) {
            JSONArray r = o.optJSONArray("resolution");
            s.append("\nResolution: ").append(r.optInt(0)).append("×").append(r.optInt(1));
        }
        JSONObject f = o.optJSONObject("features");
        try {
            if (f != null && f.length() > 0) s.append("\nUses: ").append(f.names().join(", ").replace("\"", ""));
            JSONArray p = o.optJSONArray("patches");
            s.append("\nPatches: ").append(p == null || p.length() == 0 ? "-" : p.join(", ").replace("\"", ""));
        } catch (Exception ignored) {}
        JSONArray w = o.optJSONArray("warnings");
        for (int i = 0; w != null && i < w.length(); i++) s.append("\n⚠ ").append(w.optString(i));
        if (o.optBoolean("overridden")) s.append("\n(mkxpz-compat.json applied)");
        return s.toString();
    }

    private static String iniValue(File ini, String key)
    {
        try {
            for (String line : readText(ini).split("\r?\n")) {
                int eq = line.indexOf('=');
                if (eq > 0 && line.substring(0, eq).trim().equalsIgnoreCase(key))
                    return line.substring(eq + 1).trim();
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static byte[] readBytes(File f) throws Exception
    {
        try (InputStream in = new FileInputStream(f)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[65536];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            return out.toByteArray();
        }
    }

    private static String readText(File f) throws Exception
    {
        byte[] b = readBytes(f);
        String s = new String(b, "UTF-8");
        if (s.startsWith("\uFEFF")) s = s.substring(1);
        return s;
    }
}
