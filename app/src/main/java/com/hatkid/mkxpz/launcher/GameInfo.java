package com.hatkid.mkxpz.launcher;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.Charset;
import java.util.Locale;

/**
 * Describes one RPG Maker XP/VX/VX Ace game folder and how mkxp-z should
 * start it (scripts file, RGSS version, compatibility layers...).
 */
public class GameInfo
{
    public enum Source { INTERNAL, TRADITIONAL }

    public final File dir;
    public final Source source;
    public String title;
    /** Scripts file relative to the game folder, or null if Game.ini has it. */
    public String scriptsOverride;
    public int rgssVersion;
    public boolean isOneShot;
    public boolean hasGameIni;
    public boolean incomplete;

    private GameInfo(File dir, Source source)
    {
        this.dir = dir;
        this.source = source;
    }

    /** Stable identifier for per-game data (saves, settings...). */
    public String id()
    {
        String n = dir.getName();
        if (source == Source.TRADITIONAL)
            n = "ext_" + n;
        return n.replaceAll("[^A-Za-z0-9._-]", "_");
    }

    public String description()
    {
        String engine;
        switch (rgssVersion) {
            case 2: engine = "RPG Maker VX"; break;
            case 3: engine = "RPG Maker VX Ace"; break;
            default: engine = "RPG Maker XP"; break;
        }
        return isOneShot ? engine + " · OneShot" : engine;
    }

    public static boolean looksLikeGame(File dir)
    {
        if (dir == null || !dir.isDirectory())
            return false;
        if (new File(dir, "Game.ini").isFile() || new File(dir, "mkxp.json").isFile())
            return true;
        if (new File(dir, "Game.rgssad").isFile() || new File(dir, "Game.rgss2a").isFile()
            || new File(dir, "Game.rgss3a").isFile())
            return true;
        File data = new File(dir, "Data");
        return new File(data, "Scripts.rxdata").isFile() || new File(data, "xScripts.rxdata").isFile()
            || new File(data, "Scripts.rvdata").isFile() || new File(data, "Scripts.rvdata2").isFile();
    }

    /** Returns null when {@code dir} is not a game. */
    public static GameInfo detect(File dir, Source source)
    {
        if (!looksLikeGame(dir))
            return null;

        GameInfo g = new GameInfo(dir, source);
        g.incomplete = new File(dir, ".mkxpz-importing").exists();
        File data = new File(dir, "Data");

        // Game.ini
        File ini = new File(dir, "Game.ini");
        String iniScripts = null;
        if (ini.isFile()) {
            g.hasGameIni = true;
            g.title = readIni(ini, "Title");
            iniScripts = readIni(ini, "Scripts");
        }

        // OneShot (Steam/itch): no Game.ini, scripts in Data/xScripts.rxdata
        boolean xScripts = new File(data, "xScripts.rxdata").isFile();
        if (xScripts && (new File(dir, "oneshot.exe").isFile() || new File(dir, "Wallpaper").isDirectory()
            || new File(dir, "_______.exe").isFile() || new File(dir, "steamshim.exe").isFile())) {
            g.isOneShot = true;
            if (g.title == null || g.title.isEmpty())
                g.title = "OneShot";
        }

        // Scripts file
        if (g.isOneShot) {
            g.scriptsOverride = "Data/xScripts.rxdata";
            g.rgssVersion = 1;
        } else if (iniScripts != null && !iniScripts.isEmpty()) {
            g.rgssVersion = versionFromName(iniScripts);
        } else {
            String[][] candidates = {
                {"Data/Scripts.rxdata", "1"}, {"Data/Scripts.rvdata2", "3"},
                {"Data/Scripts.rvdata", "2"}, {"Data/xScripts.rxdata", "1"},
            };
            for (String[] c : candidates) {
                if (new File(dir, c[0]).isFile()) {
                    g.scriptsOverride = c[0];
                    g.rgssVersion = Integer.parseInt(c[1]);
                    break;
                }
            }
            if (g.rgssVersion == 0) {
                if (new File(dir, "Game.rgss3a").isFile()) g.rgssVersion = 3;
                else if (new File(dir, "Game.rgss2a").isFile()) g.rgssVersion = 2;
                else g.rgssVersion = 1;
            }
        }

        if (g.title == null || g.title.trim().isEmpty())
            g.title = dir.getName();

        return g;
    }

    private static int versionFromName(String scripts)
    {
        String s = scripts.toLowerCase(Locale.ROOT);
        if (s.endsWith(".rvdata2")) return 3;
        if (s.endsWith(".rvdata")) return 2;
        return 1;
    }

    /** Minimal Game.ini reader ([Game] section, UTF-8 or Windows encodings). */
    private static String readIni(File ini, String key)
    {
        byte[] raw;
        try (FileInputStream in = new FileInputStream(ini)) {
            int len = (int) Math.min(ini.length(), 64 * 1024);
            raw = new byte[len];
            int off = 0, r;
            while (off < len && (r = in.read(raw, off, len - off)) > 0)
                off += r;
        } catch (Exception e) {
            return null;
        }

        String text = decode(raw);
        boolean inGame = false;
        try (BufferedReader br = new BufferedReader(new java.io.StringReader(text))) {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.startsWith("[")) {
                    inGame = line.equalsIgnoreCase("[Game]");
                    continue;
                }
                if (!inGame)
                    continue;
                int eq = line.indexOf('=');
                if (eq > 0 && line.substring(0, eq).trim().equalsIgnoreCase(key))
                    return line.substring(eq + 1).trim().replace('\\', '/');
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static String decode(byte[] raw)
    {
        // Strip UTF-8 BOM
        int start = (raw.length >= 3 && (raw[0] & 0xff) == 0xEF && (raw[1] & 0xff) == 0xBB
            && (raw[2] & 0xff) == 0xBF) ? 3 : 0;
        String[] charsets = {"UTF-8", "Shift_JIS", "windows-1252"};
        for (String cs : charsets) {
            try {
                java.nio.charset.CharsetDecoder dec = Charset.forName(cs).newDecoder();
                return dec.decode(java.nio.ByteBuffer.wrap(raw, start, raw.length - start)).toString();
            } catch (Exception ignored) {}
        }
        return new String(raw, start, raw.length - start, Charset.forName("ISO-8859-1"));
    }

    /** Placeholder entry for an import that was interrupted. */
    static GameInfo detectIncomplete(File dir)
    {
        GameInfo g = new GameInfo(dir, Source.INTERNAL);
        g.incomplete = true;
        g.title = dir.getName();
        g.rgssVersion = 1;
        return g;
    }
}
